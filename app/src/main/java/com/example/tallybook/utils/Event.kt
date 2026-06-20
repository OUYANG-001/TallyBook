package com.example.tallybook.utils

/**
 * 用于包装事件，确保事件只被消费一次（防止屏幕旋转等导致的重复触发）
 */
class Event<out T>(private val content: T) {

    private var hasBeenHandled = false

    /**
     * 如果事件未被处理，则返回内容并将其标记为已处理；否则返回 null
     */
    fun getContentIfNotHandled(): T? {
        return if (hasBeenHandled) {
            null
        } else {
            hasBeenHandled = true
            content
        }
    }

    /**
     * 直接获取内容，不改变已处理状态（通常用于需要多次观察的情况，如 Snackbar）
     */
    fun peekContent(): T = content
}