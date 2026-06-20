package com.example.tallybook.utils

import android.view.View
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * 将 View 的点击事件转换为 Flow，每次点击发射一个 Unit。
 */
fun View.clicks(): Flow<Unit> = callbackFlow {
    val listener = View.OnClickListener {
        trySend(Unit) // 发送点击事件
    }
    setOnClickListener(listener)
    awaitClose { setOnClickListener(null) } // 协程取消时移除监听器，防止泄漏
}