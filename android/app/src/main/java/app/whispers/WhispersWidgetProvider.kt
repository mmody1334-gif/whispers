package app.whispers

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class WhispersWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY_PAUSE, ACTION_REWIND, ACTION_FORWARD -> {
                if (PlayerService.isRunning()) {
                    PlayerService.handleWidgetAction(intent.action!!)
                } else {
                    val launch = Intent(context, MainActivity::class.java).apply {
                        putExtra("open_player", true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    context.startActivity(launch)
                }
                updateAll(context)
            }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "app.whispers.WIDGET_PLAY_PAUSE"
        const val ACTION_REWIND = "app.whispers.WIDGET_REWIND"
        const val ACTION_FORWARD = "app.whispers.WIDGET_FORWARD"

        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, WhispersWidgetProvider::class.java))
            for (id in ids) updateWidget(context, mgr, id)
        }

        private fun actionIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val i = Intent(context, WhispersWidgetProvider::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(context, reqCode, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun updateWidget(context: Context, mgr: AppWidgetManager, id: Int) {
            val ui = PlayerManager.ui.value
            val prefs = Prefs(context)
            val lang = prefs.effectiveLang()
            val last = prefs.lastProgress()

            val title = ui.bookTitle ?: last?.title ?: "whispers"
            val subtitle = ui.chapterTitle
                ?: last?.let { L.get("of_chapters_fmt", lang).format(it.chapterIndex + 1, it.chapterCount) }
                ?: L.get("greeting_sub", lang)

            val views = RemoteViews(context.packageName, R.layout.widget_player)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_sub, subtitle)
            views.setTextViewText(R.id.widget_play, if (ui.isPlaying) "❚❚" else "▶")

            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_player", ui.bookTitle != null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val openPi = PendingIntent.getActivity(context, 10, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            views.setOnClickPendingIntent(R.id.widget_rw, actionIntent(context, ACTION_REWIND, 11))
            views.setOnClickPendingIntent(R.id.widget_play, actionIntent(context, ACTION_PLAY_PAUSE, 12))
            views.setOnClickPendingIntent(R.id.widget_ff, actionIntent(context, ACTION_FORWARD, 13))

            mgr.updateAppWidget(id, views)
        }
    }
}
