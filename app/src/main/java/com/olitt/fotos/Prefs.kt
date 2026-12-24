package com.olitt.fotos

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlin.random.Random

/** Configurações salvas no aparelho. */
object Prefs {
    const val MODE_SERVER = "server"
    const val MODE_CLIENT = "client"

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("olitt", Context.MODE_PRIVATE)

    // ---- Geral ----
    fun mode(c: Context): String? = sp(c).getString("mode", null)
    fun setMode(c: Context, m: String?) = sp(c).edit().putString("mode", m).apply()

    /** Nome deste aparelho, usado como nome da pasta no servidor. */
    fun deviceName(c: Context): String {
        sp(c).getString("device_name", null)?.let { return it }
        val name = sanitize("${Build.MANUFACTURER} ${Build.MODEL}")
        sp(c).edit().putString("device_name", name).apply()
        return name
    }

    // ---- Modo servidor ----
    /** PIN de 6 dígitos que o outro celular precisa digitar para enviar fotos. */
    fun serverPin(c: Context): String {
        sp(c).getString("server_pin", null)?.let { return it }
        val pin = Random.nextInt(0, 1_000_000).toString().padStart(6, '0')
        sp(c).edit().putString("server_pin", pin).apply()
        return pin
    }

    fun serverEnabled(c: Context): Boolean = sp(c).getBoolean("server_enabled", false)
    fun setServerEnabled(c: Context, on: Boolean) = sp(c).edit().putBoolean("server_enabled", on).apply()

    // ---- Modo celular (cliente) ----
    fun host(c: Context): String? = sp(c).getString("host", null)
    fun port(c: Context): Int = sp(c).getInt("port", 0)
    fun pin(c: Context): String = sp(c).getString("pin", "") ?: ""
    fun serverName(c: Context): String = sp(c).getString("server_name", "") ?: ""

    fun saveServer(c: Context, host: String, port: Int, pin: String, name: String) =
        sp(c).edit()
            .putString("host", host)
            .putInt("port", port)
            .putString("pin", pin)
            .putString("server_name", name)
            .apply()

    fun updateAddress(c: Context, host: String, port: Int) =
        sp(c).edit().putString("host", host).putInt("port", port).apply()

    fun clearServer(c: Context) =
        sp(c).edit().remove("host").remove("port").remove("pin").remove("server_name").apply()

    fun autoBackup(c: Context): Boolean = sp(c).getBoolean("auto_backup", true)
    fun setAutoBackup(c: Context, on: Boolean) = sp(c).edit().putBoolean("auto_backup", on).apply()

    /** Maior ID do MediaStore já enviado. Fotos com ID maior são "novas". */
    fun lastId(c: Context): Long = sp(c).getLong("last_id", 0L)
    fun setLastId(c: Context, id: Long) = sp(c).edit().putLong("last_id", id).apply()

    fun sentCount(c: Context): Int = sp(c).getInt("sent_count", 0)
    fun addSent(c: Context, n: Int) = sp(c).edit().putInt("sent_count", sentCount(c) + n).apply()

    fun lastBackup(c: Context): Long = sp(c).getLong("last_backup", 0L)
    fun setLastBackup(c: Context, t: Long) = sp(c).edit().putLong("last_backup", t).apply()

    fun status(c: Context): String = sp(c).getString("status", "") ?: ""
    fun setStatus(c: Context, s: String) = sp(c).edit().putString("status", s).apply()
}
