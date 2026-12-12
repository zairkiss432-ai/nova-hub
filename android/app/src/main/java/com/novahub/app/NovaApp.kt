package com.novahub.app

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.novahub.app.data.Api
import com.novahub.app.data.ApiException
import com.novahub.app.data.AppState
import com.novahub.app.data.Prefs
import com.novahub.app.data.objs
import java.util.concurrent.TimeUnit

object Graph {
    lateinit var s: AppState
}

/** Acceso corto al estado global. */
val G: AppState get() = Graph.s

class NovaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val prefs = Prefs(this)
        Graph.s = AppState(applicationContext, prefs, Api(prefs))
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Novedades de NOVA HUB", NotificationManager.IMPORTANCE_DEFAULT)
        )
        NotifyWorker.schedule(this)
    }

    companion object { const val CHANNEL = "nova_general" }
}

class NotifyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        checkNotifications(applicationContext)
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<NotifyWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("nova_notify", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

/** Consulta las notificaciones enviadas desde el panel de administración y las muestra. */
suspend fun checkNotifications(ctx: Context) {
    val g = Graph.s
    try {
        val items = g.api.arr("GET", "/api/notifications?since=${g.prefs.lastNotifId}").objs()
        if (items.isEmpty()) return
        val maxId = items.maxOf { it.getInt("id") }
        if (!g.prefs.notifInitialized) { // primera vez: no inundar con notificaciones antiguas
            g.prefs.notifInitialized = true
            g.prefs.lastNotifId = maxId
            return
        }
        g.prefs.lastNotifId = maxId
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        items.sortedBy { it.getInt("id") }.forEach { n ->
            val notif = NotificationCompat.Builder(ctx, NovaApp.CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(n.getString("title"))
                .setContentText(n.getString("body"))
                .setStyle(NotificationCompat.BigTextStyle().bigText(n.getString("body")))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(ctx).notify(n.getInt("id"), notif)
        }
    } catch (e: ApiException) {
        // sin conexión: se reintentará en el próximo ciclo
    }
}
