package com.rescuelink.rescuelink

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MessageStoreTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test-" + UUID.randomUUID().toString() + ".db"
    private var store = MessageStore(ctx, name)
    @After fun cleanup() { store.close(); ctx.deleteDatabase(name) }
    @Test fun outboxNeedsPeerAck() {
        val id = store.enqueue("peer-a", "help")
        assertEquals(MessageStatus.PENDING, store.all().single().status)
        assertFalse(store.acknowledge(id, "peer-b"))
        assertTrue(store.markSent(id, "peer-a"))
        assertEquals(MessageStatus.SENT, store.all().single().status)
        assertTrue(store.acknowledge(id, "peer-a"))
        assertFalse(store.markFailed(id, "peer-a"))
        assertEquals(MessageStatus.DELIVERED, store.all().single().status)
    }
}