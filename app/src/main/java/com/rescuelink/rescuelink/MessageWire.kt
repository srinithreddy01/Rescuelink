package com.rescuelink.rescuelink

import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.util.UUID

// Null body denotes a receipt acknowledgement; transport must validate the peer.
data class WirePacket(val id: String, val body: String?)

object MessageWire {
    private const val VERSION = 1
    private const val MAX_BODY = 4096
    private fun idBytes(id: String): ByteArray {
        require(runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false))
        return id.toByteArray(Charsets.US_ASCII)
    }
    fun write(out: DataOutputStream, packet: WirePacket) {
        val id = idBytes(packet.id)
        val bytes = packet.body?.toByteArray(Charsets.UTF_8)
        if (bytes != null) require(packet.body!!.isNotBlank() && bytes.size in 1..MAX_BODY && String(bytes, Charsets.UTF_8) == packet.body)
        out.writeByte(VERSION)
        out.writeByte(if (bytes == null) 2 else 1)
        out.write(id)
        out.writeInt(bytes?.size ?: 0)
        if (bytes != null) out.write(bytes)
        out.flush()
    }

    fun read(input: DataInputStream): WirePacket {
        require(input.readUnsignedByte() == VERSION)
        val type = input.readUnsignedByte()
        require(type == 1 || type == 2)
        val idData = ByteArray(36)
        input.readFully(idData)
        val id = String(idData, Charsets.US_ASCII)
        require(idBytes(id).contentEquals(idData))
        val size = input.readInt()
        require(if (type == 2) size == 0 else size in 1..MAX_BODY)
        if (type == 2) return WirePacket(id, null)
        val data = ByteArray(size)
        input.readFully(data)
        val body = String(data, Charsets.UTF_8)
        require(body.isNotBlank() && body.toByteArray(Charsets.UTF_8).contentEquals(data))
        return WirePacket(id, body)
    }
}