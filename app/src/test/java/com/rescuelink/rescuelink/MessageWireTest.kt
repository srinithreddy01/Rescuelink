package com.rescuelink.rescuelink

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import org.junit.Assert.*
import org.junit.Test

class MessageWireTest {
    @Test fun roundTripAndBounds() {
        val id = "123e4567-e89b-12d3-a456-426614174000"
        val buffer = ByteArrayOutputStream()
        val out = DataOutputStream(buffer)
        MessageWire.write(out, WirePacket(id, "Hello"))
        MessageWire.write(out, WirePacket(id, null))
        val bytes = buffer.toByteArray()
        val input = DataInputStream(ByteArrayInputStream(bytes))
        assertEquals(WirePacket(id, "Hello"), MessageWire.read(input))
        assertEquals(WirePacket(id, null), MessageWire.read(input))
        assertEquals(-1, input.read())
        val broken = bytes.copyOf()
        broken[38] = 0x7f
        val failure = runCatching {
            MessageWire.read(DataInputStream(ByteArrayInputStream(broken)))
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }
}