package com.rescuelink.rescuelink
import org.junit.Assert.*
import org.junit.Test
class LocationPacketTest {
    private val minute = 60000L
    @Test fun knownWireFormat() {
        val fix = SharedFix(0.0, 0.0, 12f, minute, true)
        val bytes = byteArrayOf(0x4c, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 12, 0, 0, 0, 1)
        assertArrayEquals(bytes, LocationPacket.encode(fix))
        assertEquals(fix, LocationPacket.decode(bytes))
    }
    @Test fun boundariesAndRejections() {
        val edge = SharedFix(-90.0, 180.0, 65535f, 0xffffffffL * minute, true)
        assertEquals(edge, LocationPacket.decode(LocationPacket.encode(edge)!!))
        assertNull(LocationPacket.encode(edge.copy(latitude = 90.01)))
        assertNull(LocationPacket.encode(edge.copy(longitude = Double.NaN)))
        assertNull(LocationPacket.encode(edge.copy(accuracy = -1f)))
        assertNull(LocationPacket.encode(edge.copy(time = 0L)))
        assertNull(LocationPacket.decode(ByteArray(15)))
        val bad = LocationPacket.encode(edge)!!
        bad[1] = 2; assertNull(LocationPacket.decode(bad))
        bad[1] = 1; bad[0] = 0; assertNull(LocationPacket.decode(bad))
    }
}