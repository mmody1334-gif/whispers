package app.whispers

import android.app.Application
import app.whispers.report.ReportButton

class WhispersApp : Application() {
      override fun onCreate() {
                super.onCreate()
                        ReportButton.install(this)
      }
}
