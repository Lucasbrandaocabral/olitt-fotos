package com.olitt.fotos.server

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.olitt.fotos.copyExact
import com.olitt.fotos.photoKey
import java.io.IOException
import java.io.InputStream

/**
 * Guarda as fotos recebidas na galeria do celular-servidor, em
 * Fotos/Imagens > OlittFotos > <nome do aparelho que enviou>.
 * Usar o MediaStore faz as fotos continuarem lá mesmo se o app for desinstalado.
 */
object PhotoStore {
    private const val ROOT = "OlittFotos"

    private val collection
        get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private fun devicePath(device: String) = "${Environment.DIRECTORY_PICTURES}/$ROOT/$device/"
    private fun relPath(device: String, album: String) = "${devicePath(device)}$album/"

    data class Saved(val album: String, val name: String, val size: Long)

    /** Fotos deste aparelho que estão guardadas (as da lixeira não contam). */
    fun list(ctx: Context, device: String): List<Saved> {
        val projection = arrayOf(
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
        )
        // "_" é curinga no LIKE, então confere o começo do caminho de novo no código.
        val prefix = devicePath(device)
        val result = mutableListOf<Saved>()
        ctx.contentResolver.query(
            collection, projection, "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?", arrayOf("$prefix%"), null
        )?.use { c ->
            while (c.moveToNext()) {
                val path = c.getString(0) ?: ""
                if (path.startsWith(prefix)) {
                    result += Saved(path.removePrefix(prefix).trimEnd('/'), c.getString(1) ?: "", c.getLong(2))
                }
            }
        }
        return result
    }

    fun exists(ctx: Context, device: String, album: String, name: String, size: Long): Boolean {
        val wanted = photoKey(album, name, size)
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH}=? AND ${MediaStore.Images.Media.SIZE}=?"
        ctx.contentResolver.query(
            collection, arrayOf(MediaStore.Images.Media.DISPLAY_NAME), selection,
            arrayOf(relPath(device, album), size.toString()), null
        )?.use { c ->
            while (c.moveToNext()) if (photoKey(album, c.getString(0) ?: "", size) == wanted) return true
        }
        return false
    }

    fun save(ctx: Context, device: String, album: String, name: String, mime: String, length: Long, input: InputStream) {
        val cr = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, relPath(device, album))
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = cr.insert(collection, values) ?: throw IOException("Não foi possível criar o arquivo na galeria")
        try {
            val out = cr.openOutputStream(uri) ?: throw IOException("Não foi possível abrir o arquivo para gravar")
            out.use { copyExact(input, it, length) }
            cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            runCatching { cr.delete(uri, null, null) }
            throw e
        }
    }
}
