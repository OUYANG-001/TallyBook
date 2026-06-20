package com.example.tallybook.utils

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

class IconFontTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatTextView(context, attrs, defStyleAttr) {

    init {
        // 从 assets 加载字体文件
        try {
            val typeface = Typeface.createFromAsset(context.assets, "fonts/iconfont.ttf")
            this.typeface = typeface
        } catch (e: Exception) {
            e.printStackTrace()
            // 如果字体文件不存在，可设置默认字体或处理异常
        }
    }
}