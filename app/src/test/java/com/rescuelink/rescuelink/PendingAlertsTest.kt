package com.rescuelink.rescuelink

import org.junit.Assert.*
import org.junit.Test

class PendingAlertsTest {
    @Test fun fifo() {
        val empty = PendingAlerts()
        val q = empty.enqueue("first").enqueue("second")
        assertTrue(empty.messages.isEmpty())
        assertEquals(listOf("first", "second"), q.messages)
        assertEquals(listOf("second"), q.dismiss().messages)
        assertEquals(empty, q.dismiss().dismiss())
        assertEquals(empty, empty.dismiss())
    }
    @Test fun overflowIsCountedAndReset() {
        var q = PendingAlerts()
        for (i in 0 until PendingAlerts.LIMIT) q = q.enqueue(i.toString())
        val overflow = q.enqueue("extra").enqueue("another")
        assertEquals(PendingAlerts.LIMIT, overflow.messages.size)
        assertEquals(2, overflow.omitted)
        assertEquals("0", overflow.messages.first())
        val after = overflow.dismiss()
        assertEquals(2, after.omitted)
        assertEquals("1", after.messages.first())
        assertEquals(2, after.enqueue("new").omitted)
        assertEquals(Int.MAX_VALUE, PendingAlerts(q.messages, Int.MAX_VALUE).enqueue("x").omitted)
        var drained = overflow
        for (i in 0 until PendingAlerts.LIMIT) drained = drained.dismiss()
        assertEquals(PendingAlerts(), drained)
    }
}