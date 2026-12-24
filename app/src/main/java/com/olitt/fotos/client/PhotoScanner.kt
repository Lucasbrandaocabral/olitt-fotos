package com.olitt.fotos.client

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore

data class Photo(val id: Long, val uri: Uri, val name: String, val mime: String, val size: Long)

/** Encontra as fotos da câmera (pasta DCIM) que ainda não foram enviadas. */
object PhotoScanner {

    private val collection
        get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

    private val SELECTION =
        "${MediaStore.Images.Media._ID} > ? AND ${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"

    private fun args(afterId: Long) = arrayOf(afterId.toString(), "${Environment.DIRECTORY_DCIM}/%")

    /** Próximas fotos depois de [afterId], em ordem, no máximo [limit]. */
    fun after(ctx: Context, afterId: Long, limit: Int = 200): List<Photo> {
        val cr = ctx.contentResolver
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
        )
        val result = mutableListOf<Photo>()
        cr.query(collection, projection, SELECTION, args(afterId), "${MediaStore.Images.Media._ID} ASC")?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            while (c.moveToNext() && result.size < limit) {
                val id = c.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)
                // Tamanho real do arquivo (o valor do MediaStore às vezes está desatualizado)
                val size = runCatching { cr.openFileDescriptor(uri, "r")?.use { it.statSize } }.getOrNull()
                if (size == null || size <= 0) continue
                result += Photo(
                    id = id,
                    uri = uri,
                    name = c.getString(nameCol) ?: "foto_$id.jpg",
                    mime = c.getString(mimeCol) ?: "image/jpeg",
                    size = size,
                )
            }
        }
        return result
    }

    /** Quantas fotos ainda faltam enviar. */
    fun pendingCount(ctx: Context, afterId: Long): Int {
        ctx.contentResolver.query(collection, arrayOf(MediaStore.Images.Media._ID), SELECTION, args(afterId), null)
            ?.use { return it.count }
        return 0
    }
}
