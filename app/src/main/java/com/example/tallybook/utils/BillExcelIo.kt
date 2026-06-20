package com.example.tallybook.utils

import com.example.tallybook.data.local.entity.ExpenseRecord
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.ByteArrayInputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 账单导出/导入：标准 xlsx；兼容历史版本导出的 HTML 伪 xls。
 */
object BillExcelIo {

    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val EXPORT_FILE_PREFIX = "账单导出_"
    const val EXPORT_FILE_EXT = ".xlsx"

    data class ImportRow(
        val dateText: String,
        val typeText: String,
        val categoryText: String,
        val amount: Double,
        val note: String,
        val sourceLine: Int
    )

    private val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    fun writeXlsx(
        output: OutputStream,
        records: List<ExpenseRecord>,
        categoryNameById: Map<Int, String>,
        categoryTypeById: Map<Int, Int>
    ) {
        XSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("账单")
            val header = sheet.createRow(0)
            listOf("日期时间", "类型", "分类", "金额(元)", "备注").forEachIndexed { i, title ->
                header.createCell(i).setCellValue(title)
            }
            records.forEachIndexed { index, record ->
                val row = sheet.createRow(index + 1)
                val type = categoryTypeById[record.categoryId] ?: 1
                row.createCell(0).setCellValue(dateTimeFormat.format(Date(record.timeMillis)))
                row.createCell(1).setCellValue(if (type == 0) "收入" else "支出")
                row.createCell(2).setCellValue(categoryNameById[record.categoryId] ?: "未知分类")
                row.createCell(3).setCellValue(record.amountFen / 100.0)
                row.createCell(4).setCellValue(record.note)
            }
            repeat(5) { sheet.setColumnWidth(it, 18 * 256) }
            workbook.write(output)
        }
    }

    fun readRows(fileBytes: ByteArray): List<ImportRow> {
        if (fileBytes.isEmpty()) return emptyList()
        val head = String(fileBytes, 0, minOf(fileBytes.size, 256), Charsets.UTF_8).trimStart()
        return if (head.startsWith("<") || head.contains("<html", ignoreCase = true)) {
            readHtmlTable(fileBytes)
        } else {
            readXlsx(fileBytes)
        }
    }

    private fun readXlsx(bytes: ByteArray): List<ImportRow> {
        val rows = mutableListOf<ImportRow>()
        ByteArrayInputStream(bytes).use { input ->
            WorkbookFactory.create(input).use { workbook ->
                val sheet = workbook.getSheetAt(0)
                for (r in 1..sheet.lastRowNum) {
                    val row = sheet.getRow(r) ?: continue
                    val dateText = row.getCell(0)?.toText().orEmpty()
                    val typeText = row.getCell(1)?.toText().orEmpty()
                    val categoryText = row.getCell(2)?.toText().orEmpty()
                    val amount = row.getCell(3)?.toDoubleValue() ?: 0.0
                    val note = row.getCell(4)?.toText().orEmpty()
                    if (dateText.isBlank() && categoryText.isBlank() && amount <= 0.0) continue
                    rows.add(
                        ImportRow(
                            dateText = dateText,
                            typeText = typeText,
                            categoryText = categoryText.trim(),
                            amount = amount,
                            note = note,
                            sourceLine = r + 1
                        )
                    )
                }
            }
        }
        return rows
    }

    /** 解析旧版「HTML 伪装 xls」导出文件 */
    private fun readHtmlTable(bytes: ByteArray): List<ImportRow> {
        val html = String(bytes, Charsets.UTF_8)
        val trRegex = Regex("(?is)<tr[^>]*>(.*?)</tr>")
        val tdRegex = Regex("(?is)<td[^>]*>(.*?)</td>")
        val result = mutableListOf<ImportRow>()
        var line = 1
        trRegex.findAll(html).forEach { tr ->
            val cells = tdRegex.findAll(tr.groupValues[1])
                .map { unescapeHtml(it.groupValues[1].trim()) }
                .toList()
            if (cells.size < 4) return@forEach
            if (cells[0].contains("日期") || cells[1].contains("类型")) return@forEach
            val amount = cells.getOrNull(3)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
            result.add(
                ImportRow(
                    dateText = cells.getOrNull(0).orEmpty(),
                    typeText = cells.getOrNull(1).orEmpty(),
                    categoryText = cells.getOrNull(2).orEmpty().trim(),
                    amount = amount,
                    note = cells.getOrNull(4).orEmpty(),
                    sourceLine = line++
                )
            )
        }
        return result
    }

    fun parseTimeMillis(dateText: String): Long? {
        val text = dateText.trim()
        if (text.isBlank()) return null
        listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd", "yyyy/MM/dd HH:mm:ss", "yyyy/MM/dd").forEach { pattern ->
            runCatching {
                return SimpleDateFormat(pattern, Locale.getDefault()).parse(text)?.time
            }
        }
        return null
    }

    private fun org.apache.poi.ss.usermodel.Cell.toText(): String {
        return when (cellType) {
            CellType.STRING -> stringCellValue.orEmpty()
            CellType.NUMERIC -> if (DateUtil.isCellDateFormatted(this)) {
                dateTimeFormat.format(dateCellValue)
            } else {
                numericCellValue.toString()
            }
            CellType.BOOLEAN -> booleanCellValue.toString()
            else -> ""
        }.trim()
    }

    private fun org.apache.poi.ss.usermodel.Cell.toDoubleValue(): Double? {
        return when (cellType) {
            CellType.NUMERIC -> numericCellValue
            CellType.STRING -> stringCellValue?.replace(",", "")?.toDoubleOrNull()
            else -> null
        }
    }

    private fun unescapeHtml(raw: String): String {
        return raw
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("<[^>]+>"), "")
            .trim()
    }
}
