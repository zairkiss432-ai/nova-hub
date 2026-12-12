package com.novahub.app.features

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.net.Uri
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.novahub.app.R

data class Track(val uri: Uri, val name: String)

/** Reproductor único de la app: sigue sonando con la pantalla apagada o en otra app. */
object MusicEngine {
    private var player: MediaPlayer? = null
    var tracks by mutableStateOf<List<Track>>(emptyList())
    var idx by mutableIntStateOf(-1)
    var playing by mutableStateOf(false)
    var prepared by mutableStateOf(false)
    var dur by mutableIntStateOf(0)

    val position: Int get() = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)

    fun play(ctx: Context, i: Int, onError: () -> Unit = {}) {
        if (i !in tracks.indices) return
        val app = ctx.applicationContext
        idx = i; prepared = false; playing = false
        try {
            player?.release()
            val p = MediaPlayer()
            player = p
            p.setDataSource(app, tracks[i].uri)
            p.setOnPreparedListener { it.start(); prepared = true; playing = true; dur = it.duration; notifyService(app) }
            p.setOnCompletionListener { playing = false; if (i + 1 < tracks.size) play(app, i + 1, onError) else stop(app) }
            p.setOnErrorListener { _, _, _ -> playing = false; onError(); true }
            p.prepareAsync()
        } catch (e: Exception) { onError() }
    }

    fun toggle(ctx: Context) {
        val p = player ?: return
        if (!prepared) return
        if (playing) { p.pause(); playing = false } else { p.start(); playing = true }
        notifyService(ctx.applicationContext)
    }

    fun seek(ms: Int) { if (prepared) runCatching { player?.seekTo(ms) } }

    fun stop(ctx: Context) {
        runCatching { player?.release() }
        player = null; playing = false; prepared = false; idx = -1; dur = 0
        ctx.applicationContext.stopService(Intent(ctx.applicationContext, MusicService::class.java))
    }

    private fun notifyService(app: Context) {
        ContextCompat.startForegroundService(app, Intent(app, MusicService::class.java).putExtra("title", tracks.getOrNull(idx)?.name ?: "NOVA HUB"))
    }
}

class MusicService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { MusicEngine.stop(this); stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("nova_music", "Música", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, packageManager.getLaunchIntentForPackage(packageName), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MusicService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE
        )
        val n: Notification = NotificationCompat.Builder(this, "nova_music")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(intent?.getStringExtra("title") ?: "NOVA HUB")
            .setContentText(if (MusicEngine.playing) "Reproduciendo" else "En pausa")
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(0, "Detener", stop).build()
        startForeground(1001, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        return START_NOT_STICKY
    }
}
