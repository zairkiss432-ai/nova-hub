package com.novahub.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.novahub.app.MainActivity
import com.novahub.app.R

class NovaWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(context.packageName, R.layout.widget_nova)
            v.setOnClickPendingIntent(R.id.widget_root, pi(context, "home", 0))
            v.setOnClickPendingIntent(R.id.btn_chat, pi(context, "ai_chat", 1))
            v.setOnClickPendingIntent(R.id.btn_notes, pi(context, "notes", 2))
            v.setOnClickPendingIntent(R.id.btn_calc, pi(context, "calculator", 3))
            v.setOnClickPendingIntent(R.id.btn_web, pi(context, "browser", 4))
            manager.updateAppWidget(id, v)
        }
    }

    private fun pi(ctx: Context, route: String, code: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java)
            .putExtra("route", route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
