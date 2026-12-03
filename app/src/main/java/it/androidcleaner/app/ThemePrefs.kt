package it.androidcleaner.app

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** Salva e applica la scelta del tema (sistema / chiaro / scuro). */
object ThemePrefs {
    private const val PREFS = "settings"
    private const val KEY = "night_mode"

    fun load(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

    fun save(ctx: Context, mode: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, mode).apply()
    }

    fun apply(ctx: Context) {
        AppCompatDelegate.setDefaultNightMode(load(ctx))
    }
}
