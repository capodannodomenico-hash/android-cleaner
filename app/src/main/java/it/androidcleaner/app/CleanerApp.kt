package it.androidcleaner.app

import android.app.Application

class CleanerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemePrefs.apply(this)
    }
}
