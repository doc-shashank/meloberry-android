package com.meloberry.android.ui.common

import java.util.concurrent.atomic.AtomicLong

data class UserMessage(
    val id: Long,
    val text: String,
    val isError: Boolean = false
) {
    companion object {
        private val idGenerator = AtomicLong(1L)

        fun info(text: String): UserMessage = UserMessage(
            id = idGenerator.getAndIncrement(),
            text = text,
            isError = false
        )

        fun error(text: String): UserMessage = UserMessage(
            id = idGenerator.getAndIncrement(),
            text = text,
            isError = true
        )
    }
}
