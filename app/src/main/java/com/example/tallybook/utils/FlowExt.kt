package com.example.tallybook.utils

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow

/**
 * 节流操作符：在指定时间间隔内只发射第一个事件，忽略后续事件。
 * @param timeoutMillis 时间间隔（毫秒）
 */
fun <T> Flow<T>.throttleFirst(timeoutMillis: Long): Flow<T> = flow {
    var lastEmitTime = 0L
    collect { value ->
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastEmitTime >= timeoutMillis) {
            lastEmitTime = currentTime
            emit(value)
        }
    }
}