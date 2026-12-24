package com.olitt.fotos.server

import android.app.RecoverableSecurityException
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale

data class StoredPhoto(
    val id: Long,
    val uri: Uri,
    val name: String,
    val mime: String,
    val device: String,
    val takenAt: Long,
    /** Quando a foto some de vez da lixeira (0 se não estiver na lixeira). */
    val expiresAt: Long,
)

/** Lê e mexe nas fotos guardadas pelo servidor (pasta Imagens/OlittFotos). */
object Gallery {
    private const val ROOT = "OlittFotos"

    private val collection
        get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    val trashSupported: Boolean get() = Build.VERSION.SDK_INT >= 30

    fun load(ctx: Context, trashed: Boolean): List<StoredPhoto> {
        if (trashed && !trashSupported) return emptyList()
        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
        )
        if (Build.VERSION.SDK_INT >= 30) projection += MediaStore.MediaColumns.DATE_EXPIRES

        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?")
            putStringArray(
                ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                arrayOf("${Environment.DIRECTORY_PICTURES}/$ROOT/%")
            )
            putString(
                ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media.DATE_ADDED} DESC"
            )
            if (Build.VERSION.SDK_INT >= 30) {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, if (trashed) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE)
            }
        }

        val result = mutableListOf<StoredPhoto>()
        ctx.contentResolver.query(collection, projection.toTypedArray(), args, null)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val pathCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
            val takenCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val addedCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val expiresCol = if (Build.VERSION.SDK_INT >= 30) c.getColumnIndex(MediaStore.MediaColumns.DATE_EXPIRES) else -1
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val taken = if (c.isNull(takenCol)) 0L else c.getLong(takenCol)
                val added = c.getLong(addedCol) * 1000
                val expires = if (expiresCol >= 0 && !c.isNull(expiresCol)) c.getLong(expiresCol) * 1000 else 0L
                val device = (c.getString(pathCol) ?: "")
                    .removePrefix("${Environment.DIRECTORY_PICTURES}/$ROOT/")
                    .substringBefore('/')
                    .replace('_', ' ')
                    .ifBlank { "Outros" }
                result += StoredPhoto(
                    id = id,
                    uri = android.content.ContentUris.withAppendedId(collection, id),
                    name = c.getString(nameCol) ?: "foto",
                    mime = c.getString(mimeCol) ?: "image/jpeg",
                    device = device,
                    takenAt = if (taken > 0) taken else added,
                    expiresAt = expires,
                )
            }
        }
        return result
    }

    // ---- Ações que pedem confirmação do Android (Android 11+) ----

    fun trashRequest(ctx: Context, photos: List<StoredPhoto>, toTrash: Boolean): IntentSender? =
        if (!trashSupported) null
        else MediaStore.createTrashRequest(ctx.contentResolver, photos.map { it.uri }, toTrash).intentSender

    fun deleteForeverRequest(ctx: Context, photos: List<StoredPhoto>): IntentSender? =
        if (!trashSupported) null
        else MediaStore.createDeleteRequest(ctx.contentResolver, photos.map { it.uri }).intentSender

    /**
     * Android 10: apaga direto (não existe lixeira).
     * Se o Android pedir confirmação, devolve o pedido para a tela abrir.
     */
    fun deleteLegacy(ctx: Context, photos: List<StoredPhoto>): IntentSender? {
        for (p in photos) {
            try {
                ctx.contentResolver.delete(p.uri, null, null)
            } catch (e: RecoverableSecurityException) {
                return e.userAction.actionIntent.intentSender
            }
        }
        return null
    }

    fun edit(ctx: Context, photo: StoredPhoto) {
        val intent = Intent(Intent.ACTION_EDIT)
            .setDataAndType(photo.uri, photo.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        try {
            ctx.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, "Nenhum editor de fotos instalado", Toast.LENGTH_SHORT).show()
        }
    }

    fun share(ctx: Context, photos: List<StoredPhoto>) {
        if (photos.isEmpty()) return
        val intent = if (photos.size == 1) {
            Intent(Intent.ACTION_SEND).setType(photos[0].mime).putExtra(Intent.EXTRA_STREAM, photos[0].uri)
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(photos.map { it.uri }))
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(intent, "Compartilhar"))
    }

    // ---- Datas em português ----

    private val ptBR = Locale("pt", "BR")

    /** Agrupa por dia, calculando o nome de cada dia uma vez só. */
    fun <T> groupByDay(list: List<T>, time: (T) -> Long): Map<String, List<T>> {
        val zone = ZoneId.systemDefault()
        val labels = HashMap<Long, String>()
        return list.groupBy { item ->
            val t = time(item)
            val day = Instant.ofEpochMilli(t).atZone(zone).toLocalDate().toEpochDay()
            labels.getOrPut(day) { dayLabel(t) }
        }
    }

    fun dayLabel(millis: Long): String {
        val day = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance()
        fun sameDay(a: Calendar, b: Calendar) =
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        return when {
            sameDay(day, today) -> "Hoje"
            sameDay(day, yesterday) -> "Ontem"
            day.get(Calendar.YEAR) == today.get(Calendar.YEAR) ->
                SimpleDateFormat("EEE, d 'de' MMMM", ptBR).format(day.time).replaceFirstChar { it.uppercase() }
            else -> SimpleDateFormat("d 'de' MMMM 'de' yyyy", ptBR).format(day.time)
        }
    }

    fun fullDate(millis: Long): String =
        SimpleDateFormat("d 'de' MMMM 'de' yyyy, HH:mm", ptBR).format(millis)
}
