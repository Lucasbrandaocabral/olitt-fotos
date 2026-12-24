package com.olitt.fotos

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address

private val unsafeChars = Regex("[^A-Za-z0-9._ -]")
private val copyNumber = Regex(" \\(\\d+\\)")

/** Deixa só caracteres seguros para nomes de arquivo e pasta. */
fun sanitize(s: String): String =
    s.trim().replace(unsafeChars, "_").replace(' ', '_').take(120).ifBlank { "arquivo" }

/** Copia exatamente [length] bytes de [input] para [out]. */
fun copyExact(input: InputStream, out: OutputStream, length: Long) {
    val buf = ByteArray(64 * 1024)
    var remaining = length
    while (remaining > 0) {
        val n = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
        if (n < 0) throw IOException("Conexão interrompida no meio do envio")
        out.write(buf, 0, n)
        remaining -= n
    }
    out.flush()
}

/** IPv4 deste aparelho na rede Wi-Fi, ex.: 192.168.0.227 */
fun localIpv4(ctx: Context): String? {
    val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
    val lp = cm.getLinkProperties(cm.activeNetwork) ?: return null
    return lp.linkAddresses
        .map { it.address }
        .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
        ?.hostAddress
}

private fun granted(ctx: Context, perm: String) =
    ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

/** Permissões para ler as fotos da câmera. */
fun photoPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        Manifest.permission.ACCESS_MEDIA_LOCATION,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.ACCESS_MEDIA_LOCATION,
    )
    else -> arrayOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.ACCESS_MEDIA_LOCATION,
    )
}

/** Sem esta permissão, o Android tira o local (GPS) da foto. */
fun canReadLocation(ctx: Context): Boolean = granted(ctx, Manifest.permission.ACCESS_MEDIA_LOCATION)

/**
 * Identifica a mesma foto nos dois celulares: álbum + nome + tamanho.
 * Ignora a extensão e o " (1)" que o Android acrescenta em nomes repetidos.
 */
fun photoKey(album: String, name: String, size: Long): String {
    val base = name.replace(copyNumber, "").let { if (it.startsWith(".")) it else it.substringBefore('.') }
    return "$album|$base|$size"
}

fun notificationPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()

fun hasPhotoPermission(ctx: Context): Boolean = when {
    Build.VERSION.SDK_INT >= 34 ->
        granted(ctx, Manifest.permission.READ_MEDIA_IMAGES) ||
            granted(ctx, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> granted(ctx, Manifest.permission.READ_MEDIA_IMAGES)
    else -> granted(ctx, Manifest.permission.READ_EXTERNAL_STORAGE)
}

/** Acesso só a algumas fotos (Android 14+). O backup automático não pega fotos novas nesse caso. */
fun hasOnlyPartialPhotoAccess(ctx: Context): Boolean =
    Build.VERSION.SDK_INT >= 34 &&
        !granted(ctx, Manifest.permission.READ_MEDIA_IMAGES) &&
        granted(ctx, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

fun isIgnoringBattery(ctx: Context): Boolean =
    ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

/** Pede para o Android não "matar" o app para economizar bateria. */
@SuppressLint("BatteryLife")
fun askIgnoreBattery(ctx: Context) {
    if (isIgnoringBattery(ctx)) return
    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(intent) }.onFailure {
        runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
