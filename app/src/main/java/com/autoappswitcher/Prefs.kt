package com.autoappswitcher

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("ais", Context.MODE_PRIVATE)

    fun apps(c: Context): List<String> =
        sp(c).getString("apps", "")!!.split(",").filter { it.isNotBlank() }

    fun saveApps(c: Context, l: List<String>) =
        sp(c).edit().putString("apps", l.joinToString(",")).apply()

    fun d1(c: Context) = sp(c).getInt("d1", 15)
    fun d2(c: Context) = sp(c).getInt("d2", 10)
    /** 0 = tanpa batas (sampai STOP) */
    fun maxCycles(c: Context) = sp(c).getInt("cycles", 0)

    fun saveSettings(c: Context, d1: Int, d2: Int, cycles: Int) =
        sp(c).edit().putInt("d1", d1).putInt("d2", d2).putInt("cycles", cycles).apply()
}
