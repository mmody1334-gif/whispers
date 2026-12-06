// Control-room report button for Android. Drop into the app, then call ReportButton.install(application) in Application.onCreate().
// Allowlisted payload only: project (via token), app version, coarse device (Android release + model), error code, short message.
// No logs, no URLs, no account or personal data.
package app.whispers.report

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object ReportButton {
      private const val EP = "https://dock-9f3k.pages.dev/r"
      private const val TOKEN = "yk85BzNvKmNgp5xbA31pv-sP"
      private const val TAG = "cr_report"

      fun install(app: Application) {
                val prefs = app.getSharedPreferences(TAG, Context.MODE_PRIVATE)
                        val prev = Thread.getDefaultUncaughtExceptionHandler()
                                Thread.setDefaultUncaughtExceptionHandler { t, e ->
                                              prefs.edit().putString("crash", "crash " + e.javaClass.simpleName).apply()
                                                          prev?.uncaughtException(t, e)
                                }
                                        prefs.getString("crash", null)?.let { send(app, "انهيار في النسخة السابقة", it); prefs.edit().remove("crash").apply() }
                                                app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                                                              override fun onActivityResumed(a: Activity) { attach(a) }
                                                                          override fun onActivityCreated(a: Activity, b: Bundle?) {}
                                                                                      override fun onActivityStarted(a: Activity) {}
                                                                                                  override fun onActivityPaused(a: Activity) {}
                                                                                                              override fun onActivityStopped(a: Activity) {}
                                                                                                                          override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
                                                                                                                                      override fun onActivityDestroyed(a: Activity) {}        })
      }

          private fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

              private fun attach(a: Activity) {
                        val root = a.window.decorView as? ViewGroup ?: return
                        if (root.findViewWithTag<View>(TAG) != null) return
                        val box = LinearLayout(a).apply { tag = TAG; orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; alpha = 0.85f }
                                val dot = object : View(a) {
                                              override fun onDraw(c: android.graphics.Canvas) {
                                                                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E5383B") }
                                                                                val w = width / 100f; val h = height / 100f
                                                                c.drawRect(32 * w, 22 * h, 38 * w, 78 * h, p)
                                                                                val path = Path().apply { moveTo(38 * w, 24 * h); lineTo(72 * w, 24 * h); lineTo(64 * w, 38 * h); lineTo(72 * w, 52 * h); lineTo(38 * w, 52 * h); close() }
                                                                                                c.drawPath(path, p)
                                              }
                                }.apply {
                                              background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(235, 255, 255, 255)); setStroke(1, Color.argb(30, 0, 0, 0)) }
                                                          layoutParams = LinearLayout.LayoutParams(dp(a, 30), dp(a, 30))
                                                                      contentDescription = "أبلغ عن مشكلة"
                                }
                                        val label = TextView(a).apply { text = "أبلغ عن مشكلة"; textSize = 10f; setTextColor(Color.parseColor("#8A8AA0")); setPadding(dp(a, 6), 0, 0, 0) }
                                                box.addView(dot); box.addView(label)
                                                        dot.setOnClickListener { label.text = "جاري الإرسال…"; thread { val ok = send(a, "بلاغ من زر الإبلاغ", ""); a.runOnUiThread { label.text = if (ok) "تم الإرسال، شكرا" else "تعذر الإرسال"; label.postDelayed({ label.text = "أبلغ عن مشكلة" }, 4000) } } }
                                                                val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply { setMargins(dp(a, 10), 0, 0, dp(a, 8)) }
                                                                        root.addView(box, lp)
              }

                  private fun send(c: Context, msg: String, code: String): Boolean = try {
                            val v = try { c.packageManager.getPackageInfo(c.packageName, 0).versionName } catch (e: Exception) { "?" }
                                    val body = JSONObject().put("t", TOKEN).put("v", v).put("m", msg).put("c", code).put("d", "android/" + Build.VERSION.RELEASE + " " + Build.MODEL).toString()
                                            val cn = URL(EP).openConnection() as HttpURLConnection
                            cn.requestMethod = "POST"; cn.doOutput = true; cn.connectTimeout = 8000; cn.readTimeout = 8000
                            cn.setRequestProperty("Content-Type", "text/plain")
                                    cn.outputStream.use { it.write(body.toByteArray()) }
                                            cn.responseCode in 200..299
                  } catch (e: Exception) { false }
}
