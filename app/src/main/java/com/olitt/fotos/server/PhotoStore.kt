package com.olitt.fotos.server

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.olitt.fotos.copyExact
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

    private fun relPath(device: String) = "${Environment.DIRECTORY_PICTURES}/$ROOT/$device/"

    fun exists(ctx: Context, device: String, name: String, size: Long): Boolean {
        val selection =
            "${MediaStore.Images.Media.RELATIVE_PATH}=? AND ${MediaStore.Images.Media.DISPLAY_NAME}=? AND ${MediaStore.Images.Media.SIZE}=?"
        val args = arrayOf(relPath(device), name, size.toString())
        ctx.contentResolver.query(collection, arrayOf(MediaStore.Images.Media._ID), selection, args, null)
            ?.use { return it.count > 0 }
        return false
    }

    fun save(ctx: Context, device: String, name: String, mime: String, length: Long, input: InputStream) {
        val cr = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, relPath(device))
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

    /** Quantas fotos já foram guardadas por este app. */
    fun count(ctx: Context): Int {
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("${Environment.DIRECTORY_PICTURES}/$ROOT/%")
        ctx.contentResolver.query(collection, arrayOf(MediaStore.Images.Media._ID), selection, args, null)
            ?.use { return it.count }
        return 0
    }
}
