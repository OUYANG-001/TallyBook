package com.example.tallybook.utils

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.EditText
import android.widget.TextView
import android.os.Handler
import android.os.Looper
import com.example.tallybook.R
import java.util.Locale

/**
 * Element Plus 风格 Dialog 工具（圆角卡片、标题栏、分割线、主色按钮）。
 * 用于异常支出预警、拍照来源、语音聆听/解析结果、修改账单、确认操作等场景。
 */
object ElementPlusDialog {

    /** 轻量加载弹窗句柄，分析图片等耗时操作结束后需 [dismissLoading]。 */
    class LoadingHandle internal constructor(private val dialog: Dialog) {
        fun dismiss() {
            if (dialog.isShowing) dialog.dismiss()
        }
    }

    private val tipHandler = Handler(Looper.getMainLooper())
    private var activeLoadingDialog: Dialog? = null

    data class AbnormalExpenseAlertUi(
        val categoryName: String,
        val amountYuan: Double,
        val avgYuan: Double?,
        val triggeredLayers: List<String>,
        val reasons: List<String>,
        val currentBillLine: String,
        val historySampleLines: List<String>,
        val robustSampleLines: List<String>,
        val showBudgetOnlyNote: Boolean
    )

    enum class PhotoSource {
        CAMERA,
        SINGLE_ALBUM,
        MULTI_ALBUM
    }

    /** 语音解析完成后展示的结构化字段。 */
    data class VoiceParseResultUi(
        val rawText: String,
        val recordTypeLabel: String,
        val amountText: String?,
        val dateText: String,
        val categoryName: String?
    )

    /** 首页账单修改弹窗的展示数据。 */
    data class EditBillUi(
        val recordTypeLabel: String,
        val categoryName: String,
        val amountText: String,
        val note: String
    )

    /** 添加分类预算弹窗，供外部更新已选分类名称。 */
    class AddCategoryBudgetHandle(
        val dialog: Dialog,
        val tvSelectedCategoryName: TextView,
        val etAmount: EditText
    )

    fun showAddCategoryBudget(
        context: Context,
        onPickCategory: () -> Unit,
        onSave: (amountYuan: String) -> Boolean
    ): AddCategoryBudgetHandle {
        val dialog = createDialog(context)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_add_category_budget, null)

        val tvSelectedCategoryName = root.findViewById<TextView>(R.id.tvSelectedCategoryName)
        val etAmount = root.findViewById<EditText>(R.id.etAmount)
        tvSelectedCategoryName.text = "未选择"

        root.findViewById<View>(R.id.btnPickCategory).setOnClickListener { onPickCategory() }
        root.findViewById<View>(R.id.btnClose).setOnClickListener { dialog.dismiss() }
        root.findViewById<View>(R.id.btnCancel).setOnClickListener { dialog.dismiss() }
        root.findViewById<View>(R.id.btnConfirm).setOnClickListener {
            val amountStr = etAmount.text?.toString()?.trim().orEmpty()
            if (amountStr.isBlank()) {
                showMessage(context, "提示", "请输入预算金额", confirmText = "知道了")
                return@setOnClickListener
            }
            val amountYuan = amountStr.toDoubleOrNull()
            if (amountYuan == null || amountYuan < 0) {
                showMessage(context, "提示", "请输入有效的预算金额", confirmText = "知道了")
                return@setOnClickListener
            }
            if (onSave(amountStr)) {
                dialog.dismiss()
            }
        }

        showWithMargin(context, dialog, root)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        return AddCategoryBudgetHandle(dialog, tvSelectedCategoryName, etAmount)
    }

    fun showEditBill(
        context: Context,
        ui: EditBillUi,
        onConfirm: (amountYuan: Double, note: String) -> Unit
    ): Dialog {
        val dialog = createDialog(context)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_edit_bill, null)

        root.findViewById<TextView>(R.id.tvRecordType).text = ui.recordTypeLabel
        root.findViewById<TextView>(R.id.tvCategoryName).text = ui.categoryName

        val inputAmount = root.findViewById<EditText>(R.id.etEditAmount)
        val inputNote = root.findViewById<EditText>(R.id.etEditNote)
        inputAmount.setText(ui.amountText)
        inputAmount.setSelection(inputAmount.text?.length ?: 0)
        inputNote.setText(ui.note)

        root.findViewById<View>(R.id.btnClose).setOnClickListener { dialog.dismiss() }
        root.findViewById<View>(R.id.btnCancel).setOnClickListener { dialog.dismiss() }
        root.findViewById<View>(R.id.btnConfirm).setOnClickListener {
            val amountStr = inputAmount.text?.toString()?.trim().orEmpty()
            if (amountStr.isBlank()) {
                showMessage(context, "提示", "请输入金额", confirmText = "知道了")
                return@setOnClickListener
            }
            val amountYuan = amountStr.toDoubleOrNull()
            if (amountYuan == null || amountYuan <= 0) {
                showMessage(context, "提示", "请输入有效的金额", confirmText = "知道了")
                return@setOnClickListener
            }
            dialog.dismiss()
            onConfirm(amountYuan, inputNote.text?.toString().orEmpty())
        }

        showWithMargin(context, dialog, root)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        inputAmount.requestFocus()
        return dialog
    }

    fun showVoiceParseResult(context: Context, ui: VoiceParseResultUi): Dialog {
        val dialog = createDialog(context)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_voice_parse_result, null)

        root.findViewById<TextView>(R.id.tvRawText).text = ui.rawText

        val container = root.findViewById<LinearLayout>(R.id.containerParsedFields)
        container.removeAllViews()
        container.addView(createFieldRow(context, "类型", ui.recordTypeLabel, R.color.el_text_primary))
        val amountDisplay = ui.amountText?.let { "¥$it" } ?: "未识别"
        val amountColor = if (ui.amountText != null) R.color.el_primary else R.color.el_warning
        container.addView(createFieldRow(context, "金额", amountDisplay, amountColor))
        container.addView(createFieldRow(context, "日期", ui.dateText, R.color.el_text_primary))
        val categoryDisplay = ui.categoryName ?: "未匹配"
        val categoryColor = if (ui.categoryName != null) R.color.el_text_primary else R.color.el_warning
        container.addView(createFieldRow(context, "分类", categoryDisplay, categoryColor))

        bindDismiss(root, dialog, R.id.btnClose, R.id.btnConfirm)
        showWithMargin(context, dialog, root)
        return dialog
    }

    fun showAbnormalExpenseAlert(context: Context, ui: AbnormalExpenseAlertUi): Dialog {
        val dialog = createDialog(context)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_abnormal_expense_alert, null)

        root.findViewById<TextView>(R.id.tvAmountHighlight).text =
            String.format(Locale.getDefault(), "¥%.2f", ui.amountYuan)
        val categoryText = buildString {
            append("分类：").append(ui.categoryName)
            ui.avgYuan?.let {
                append("  ·  近期均值约 ¥").append(String.format(Locale.getDefault(), "%.2f", it))
            }
        }
        root.findViewById<TextView>(R.id.tvCategoryHighlight).text = categoryText
        root.findViewById<TextView>(R.id.tvCurrentBill).text = ui.currentBillLine

        val tagsContainer = root.findViewById<LinearLayout>(R.id.containerTriggeredTags)
        tagsContainer.removeAllViews()
        ui.triggeredLayers.forEach { label ->
            tagsContainer.addView(createTagView(context, label))
        }

        val reasonsContainer = root.findViewById<LinearLayout>(R.id.containerReasons)
        reasonsContainer.removeAllViews()
        ui.reasons.forEach { reason ->
            reasonsContainer.addView(createBulletView(context, reason))
        }

        bindSampleSection(
            context,
            root,
            R.id.sectionHistorySamples,
            R.id.containerHistorySamples,
            ui.historySampleLines
        )
        bindSampleSection(
            context,
            root,
            R.id.sectionRobustSamples,
            R.id.containerRobustSamples,
            ui.robustSampleLines
        )

        root.findViewById<TextView>(R.id.tvBudgetOnlyNote).visibility =
            if (ui.showBudgetOnlyNote) View.VISIBLE else View.GONE

        bindDismiss(root, dialog, R.id.btnClose, R.id.btnConfirm)
        showWithMargin(context, dialog, root)
        return dialog
    }

    fun showPhotoSourceChooser(
        context: Context,
        onSelected: (PhotoSource) -> Unit
    ): Dialog {
        val dialog = createDialog(context)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_photo_source_chooser, null)

        root.findViewById<View>(R.id.optionCamera).setOnClickListener {
            dialog.dismiss()
            onSelected(PhotoSource.CAMERA)
        }
        root.findViewById<View>(R.id.optionSingleAlbum).setOnClickListener {
            dialog.dismiss()
            onSelected(PhotoSource.SINGLE_ALBUM)
        }
        root.findViewById<View>(R.id.optionMultiAlbum).setOnClickListener {
            dialog.dismiss()
            onSelected(PhotoSource.MULTI_ALBUM)
        }
        bindDismiss(root, dialog, R.id.btnClose, R.id.btnCancel)
        showWithMargin(context, dialog, root)
        return dialog
    }

    /**
     * Element Plus 风格确认弹窗（取消 + 确认）。
     * @param confirmDanger 为 true 时确认按钮使用危险色，适用于注销等不可逆操作。
     */
    fun showConfirm(
        context: Context,
        title: String,
        message: String,
        cancelText: String = "取消",
        confirmText: String = "确定",
        confirmDanger: Boolean = false,
        warningItemsTitle: String? = null,
        warningItems: List<String> = emptyList(),
        onConfirm: () -> Unit
    ): Dialog {
        val dialog = createDialog(context)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_element_confirm, null)

        root.findViewById<TextView>(R.id.tvTitle).text = title
        root.findViewById<TextView>(R.id.tvMessage).text = message
        root.findViewById<TextView>(R.id.btnCancel).text = cancelText
        val btnConfirm = root.findViewById<TextView>(R.id.btnConfirm)
        btnConfirm.text = confirmText
        if (confirmDanger) {
            btnConfirm.setBackgroundResource(R.drawable.bg_el_btn_danger)
            btnConfirm.setTextColor(context.getColor(R.color.white))
        }

        val sectionWarning = root.findViewById<View>(R.id.sectionWarningItems)
        val containerWarning = root.findViewById<LinearLayout>(R.id.containerWarningItems)
        if (warningItems.isNotEmpty()) {
            sectionWarning.visibility = View.VISIBLE
            warningItemsTitle?.let {
                root.findViewById<TextView>(R.id.tvWarningItemsTitle).text = it
            }
            containerWarning.removeAllViews()
            warningItems.forEach { item ->
                containerWarning.addView(createBulletView(context, item))
            }
        } else {
            sectionWarning.visibility = View.GONE
        }

        root.findViewById<View>(R.id.btnClose).setOnClickListener { dialog.dismiss() }
        root.findViewById<View>(R.id.btnCancel).setOnClickListener { dialog.dismiss() }
        btnConfirm.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }

        showWithMargin(context, dialog, root)
        return dialog
    }

    /** Element Plus Message 风格轻提示：顶部小窗，自动消失。 */
    fun showTip(context: Context, message: String, durationMs: Long = 2600L) {
        val dialog = Dialog(context, R.style.Theme_TallyBook_ElementDialog)
        val root = LayoutInflater.from(context).inflate(R.layout.view_el_tip_message, null)
        root.findViewById<TextView>(R.id.tvTipMessage).text = message
        dialog.setContentView(root)
        dialog.setCancelable(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            )
            val topMargin = (72 * context.resources.displayMetrics.density).toInt()
            val horizontalMargin = (24 * context.resources.displayMetrics.density).toInt()
            val contentWidth = context.resources.displayMetrics.widthPixels - horizontalMargin * 2
            setLayout(contentWidth, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            attributes = attributes.apply { y = topMargin }
        }
        dialog.show()
        tipHandler.postDelayed({ if (dialog.isShowing) dialog.dismiss() }, durationMs)
    }

    /** 居中加载弹窗，用于拍照分析等等待场景。 */
    fun showLoading(context: Context, message: String): LoadingHandle {
        dismissLoading()
        val dialog = createDialog(context)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_el_loading, null)
        root.findViewById<TextView>(R.id.tvLoadingMessage).text = message
        dialog.setContentView(root)
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val marginPx = (24 * context.resources.displayMetrics.density).toInt()
            val maxWidthPx = (320 * context.resources.displayMetrics.density).toInt()
            val screenWidth = context.resources.displayMetrics.widthPixels
            val contentWidth = (screenWidth - marginPx * 2).coerceAtMost(maxWidthPx)
            setLayout(contentWidth, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
        }
        activeLoadingDialog = dialog
        dialog.show()
        return LoadingHandle(dialog)
    }

    fun dismissLoading() {
        activeLoadingDialog?.let { if (it.isShowing) it.dismiss() }
        activeLoadingDialog = null
    }

    fun showMessage(
        context: Context,
        title: String,
        message: String,
        confirmText: String = "知道了",
        showSuccessIcon: Boolean = false
    ): Dialog {
        val dialog = createDialog(context)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_element_message, null)
        root.findViewById<TextView>(R.id.tvTitle).text = title
        root.findViewById<TextView>(R.id.tvMessage).text = message
        root.findViewById<TextView>(R.id.btnConfirm).text = confirmText
        val icon = root.findViewById<ImageView>(R.id.ivTitleIcon)
        val titleView = root.findViewById<TextView>(R.id.tvTitle)
        if (showSuccessIcon) {
            icon.visibility = View.VISIBLE
        } else {
            icon.visibility = View.GONE
            (titleView.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = 0
        }
        bindDismiss(root, dialog, R.id.btnClose, R.id.btnConfirm)
        showWithMargin(context, dialog, root)
        return dialog
    }

    /** 与 [showAbnormalExpenseAlert] 弹窗文案一致，供系统通知栏复用。 */
    fun buildAbnormalExpenseNotificationText(ui: AbnormalExpenseAlertUi): String = buildString {
        append("【触发的预警层级】\n")
        ui.triggeredLayers.forEach { append("· $it\n") }
        append("\n【说明】\n")
        append(
            "检测到异常支出：${ui.categoryName} ¥${
                String.format(Locale.getDefault(), "%.2f", ui.amountYuan)
            }"
        )
        ui.avgYuan?.let {
            append("（近期 20 笔支出均值约 ¥${String.format(Locale.getDefault(), "%.2f", it)}）")
        }
        append("。\n")
        append(ui.reasons.joinToString("\n") { "· $it" })
    }

    private fun createDialog(context: Context): Dialog =
        Dialog(context, R.style.Theme_TallyBook_ElementDialog)

    private fun showWithMargin(context: Context, dialog: Dialog, root: View) {
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val marginPx = (24 * context.resources.displayMetrics.density).toInt()
            val maxWidthPx = (420 * context.resources.displayMetrics.density).toInt()
            val screenWidth = context.resources.displayMetrics.widthPixels
            val contentWidth = (screenWidth - marginPx * 2).coerceAtMost(maxWidthPx)
            setLayout(contentWidth, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
        }
        dialog.show()
    }

    private fun bindDismiss(root: View, dialog: Dialog, vararg dismissViewIds: Int) {
        dismissViewIds.forEach { id ->
            root.findViewById<View>(id).setOnClickListener { dialog.dismiss() }
        }
    }

    private fun bindSampleSection(
        context: Context,
        root: View,
        sectionId: Int,
        containerId: Int,
        lines: List<String>
    ) {
        val section = root.findViewById<View>(sectionId)
        val container = root.findViewById<LinearLayout>(containerId)
        if (lines.isEmpty()) {
            section.visibility = View.GONE
            return
        }
        section.visibility = View.VISIBLE
        container.removeAllViews()
        lines.forEachIndexed { index, line ->
            container.addView(createSampleLineView(context, index + 1, line))
        }
    }

    private fun createFieldRow(context: Context, label: String, value: String, valueColorRes: Int): View {
        val row = LayoutInflater.from(context).inflate(R.layout.item_el_dialog_field_row, null)
        row.findViewById<TextView>(R.id.tvFieldLabel).text = label
        row.findViewById<TextView>(R.id.tvFieldValue).apply {
            text = value
            setTextColor(context.getColor(valueColorRes))
        }
        return row
    }

    private fun createTagView(context: Context, text: String): TextView {
        val density = context.resources.displayMetrics.density
        return TextView(context).apply {
            this.text = text
            setTextColor(context.getColor(R.color.el_warning))
            textSize = 12f
            setBackgroundResource(R.drawable.bg_el_tag_warning)
            val h = (6 * density).toInt()
            val w = (10 * density).toInt()
            setPadding(w, h, w, h)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = (6 * density).toInt()
            layoutParams = lp
        }
    }

    private fun createBulletView(context: Context, text: String): TextView {
        val view = LayoutInflater.from(context)
            .inflate(R.layout.item_el_dialog_bullet, null) as TextView
        view.text = "· $text"
        return view
    }

    private fun createSampleLineView(context: Context, index: Int, line: String): TextView {
        val view = LayoutInflater.from(context)
            .inflate(R.layout.item_el_dialog_bullet, null) as TextView
        view.text = "$index. $line"
        view.setTextColor(context.getColor(R.color.el_text_secondary))
        return view
    }
}
