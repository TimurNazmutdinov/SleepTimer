package com.example.sleeptimer

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("p", Context.MODE_PRIVATE)

    var stepMin: Int
        get() = sp.getInt("step", 30)
        set(v) = sp.edit().putInt("step", v).apply()
    var fade: Boolean
        get() = sp.getBoolean("fade", true)
        set(v) = sp.edit().putBoolean("fade", v).apply()
    var lastMin: Int
        get() = sp.getInt("last", 30)
        set(v) = sp.edit().putInt("last", v).apply()
    var adminAsked: Boolean
        get() = sp.getBoolean("adminAsked", false)
        set(v) = sp.edit().putBoolean("adminAsked", v).apply()
    var lastCheck: Long
        get() = sp.getLong("lastCheck", 0L)
        set(v) = sp.edit().putLong("lastCheck", v).apply()
    /** Громкость до плавного убавления (-1 = не меняли). Нужна, чтобы вернуть звук, если сервис убили. */
    var savedVol: Int
        get() = sp.getInt("savedVol", -1)
        set(v) = sp.edit().putInt("savedVol", v).apply()
}
