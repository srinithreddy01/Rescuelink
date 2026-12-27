package com.rescuelink.rescuelink

data class PendingAlerts(val messages: List<String> = emptyList(), val omitted: Int = 0) {
    fun enqueue(message: String): PendingAlerts =
        if (messages.size < LIMIT) copy(messages = messages + message) else copy(omitted = if (omitted < Int.MAX_VALUE) omitted + 1 else omitted)

    fun dismiss(): PendingAlerts =
        if (messages.isEmpty()) this else if (messages.size == 1) PendingAlerts() else copy(
            messages = messages.drop(1)
        )

    companion object {
        const val LIMIT = 20
    }
}