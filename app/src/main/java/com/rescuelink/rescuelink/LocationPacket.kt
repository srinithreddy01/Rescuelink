package com.rescuelink.rescuelink

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.*
import java.nio.ByteBuffer
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class SharedFix(val latitude: Double, val longitude: Double, val accuracy: Float, val time: Long, val test: Boolean)

object LocationPacket {
    fun encode(f: SharedFix): ByteArray? {
        if (!f.latitude.isFinite() || !f.longitude.isFinite()) return null
        if (f.latitude !in -90.0..90.0 || f.longitude !in -180.0..180.0) return null
        if (!f.accuracy.isFinite() || f.accuracy < 0f) return null
        val minutes = f.time / 60000L
        if (minutes !in 1L..0xffffffffL) return null
        if (f.accuracy > 65535f) return null
        val b = ByteBuffer.allocate(16)
        b.put(0x4c.toByte())
        b.put(if (f.test) 1.toByte() else 0.toByte())
        b.putInt((f.latitude * 100000).roundToInt())
        b.putInt((f.longitude * 100000).roundToInt())
        b.putShort(f.accuracy.roundToInt().toShort())
        b.putInt(minutes.toInt())
        return b.array()
    }

    fun decode(data: ByteArray): SharedFix? {
        if (data.size != 16) return null
        val b = ByteBuffer.wrap(data)
        if (b.get() != 0x4c.toByte()) return null
        val kind = b.get().toInt()
        if (kind !in 0..1) return null
        val lat = b.int / 100000.0
        val lon = b.int / 100000.0
        val acc = (b.short.toInt() and 0xffff).toFloat()
        val time = (b.int.toLong() and 0xffffffffL) * 60000L
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0 || time == 0L) return null
        return SharedFix(lat, lon, acc, time, kind == 1)
    }

    fun describe(f: SharedFix): String {
        val date = DateFormat.getDateTimeInstance().format(Date(f.time))
        return String.format(Locale.US, "%.5f, %.5f; ~%.0f m; fix %s", f.latitude, f.longitude, f.accuracy, date)
    }
}

class LocationCapture(private val context: Context) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var listener: LocationListener? = null
    private var timeout: Runnable? = null
    private var generation = 0

    fun cancel() {
        generation++
        listener?.let { try { manager.removeUpdates(it) } catch (_: Exception) {} }
        listener = null
        timeout?.let { handler.removeCallbacks(it) }
        timeout = null
    }

    @SuppressLint("MissingPermission")
    fun request(onResult: (SharedFix?, String) -> Unit) {
        cancel()
        val token = generation
        val fine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            onResult(null, "Location permission denied")
            return
        }
        val providers = mutableListOf<String>()
        try {
            if (fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                providers.add(LocationManager.GPS_PROVIDER)
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                providers.add(LocationManager.NETWORK_PROVIDER)
        } catch (_: Exception) {
            onResult(null, "Location unavailable")
            return
        }
        if (providers.isEmpty()) {
            onResult(null, "Enable device location and try again")
            return
        }
        val l = object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                if (token != generation) return
                val age = SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos
                if (age < 0L || age > 120_000_000_000L || !loc.hasAccuracy()) return
                val fix = SharedFix(loc.latitude, loc.longitude, loc.accuracy, loc.time, false)
                if (LocationPacket.encode(fix) == null) return
                cancel()
                onResult(fix, "Location ready")
            }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Deprecated in Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        listener = l
        val t = Runnable {
            if (token == generation) {
                cancel()
                onResult(null, "No fresh location within 20 seconds")
            }
        }
        timeout = t
        try {
            providers.forEach { manager.requestLocationUpdates(it, 0L, 0f, l, Looper.getMainLooper()) }
            handler.postDelayed(t, 20_000L)
        } catch (_: Exception) {
            cancel()
            onResult(null, "Unable to request location")
        }
    }
}