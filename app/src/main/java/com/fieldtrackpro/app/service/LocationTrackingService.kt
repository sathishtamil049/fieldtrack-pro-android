package com.fieldtrackpro.app.service

import android.annotation.SuppressLint
import android.app.*
import android.content.Intent
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.fieldtrackpro.app.R
import com.fieldtrackpro.app.data.*
import com.google.android.gms.location.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class LocationTrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var callback: LocationCallback

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        val ch = NotificationChannel("ftp_gps", "FieldTrack Live GPS", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        startForeground(101, NotificationCompat.Builder(this, "ftp_gps")
            .setContentTitle("FieldTrack Pro")
            .setContentText("Active trip GPS tracking running")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build())
        startUpdates()
    }

    @SuppressLint("MissingPermission")
    private fun startUpdates() {
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L).setMinUpdateIntervalMillis(5_000L).build()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val ts = fmt.format(Date())
                scope.launch {
                    val dao = LocalGpsDb.get(applicationContext).gpsDao()
                    dao.insert(PendingGpsEntity(latitude = loc.latitude, longitude = loc.longitude, accuracy = loc.accuracy, speed = loc.speed, heading = loc.bearing, recordedAt = ts))
                    try {
                        val batch = dao.getBatch()
                        if (batch.isNotEmpty()) {
                            val res = ApiClient.create(applicationContext).uploadGpsBatch(GpsBatchPayload(batch.map {
                                GpsPointPayload(it.latitude, it.longitude, it.accuracy, it.speed, it.heading, it.recordedAt)
                            }))
                            if (res.status == "ok") dao.deleteByIds(batch.map { it.id })
                        }
                    } catch (_: Exception) {}
                }
            }
        }
        fusedClient.requestLocationUpdates(req, callback, Looper.getMainLooper())
    }

    override fun onDestroy() {
        fusedClient.removeLocationUpdates(callback)
        scope.cancel()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
