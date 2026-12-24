package com.olitt.fotos.client

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.olitt.fotos.canReadLocation
import com.olitt.fotos.photoKey
import com.olitt.fotos.sanitize
import com.olitt.fotos.server.StoredPhoto

/** Uma foto deste celular. [album] é o nome da pasta, já pronto para usar no servidor. */
data class Photo(
    val id: Long,
    val uri: Uri,
    val name: String,
    val mime: String,
    val size: Long,
    val albumId: String,
    val albumTitle: String,
    val takenAt: Long,
) {
    val album: String get() = sanitize(albumTitle)

    fun key(sentSize: Long = size) = photoKey(album, sanitize(name), sentSize)

    /** Endereço que mantém o local (GPS) gravado na foto, quando permitido. */
    fun readUri(ctx: Context): Uri = if (canReadLocation(ctx)) MediaStore.setRequireOriginal(uri) else uri

    fun toView() = StoredPhoto(id, uri, name, mime, albumTitle, takenAt, 0L)
}

data class Album(val id: String, val title: String, val photos: List<Photo>)

object PhotoScanner {
    private val collection
        get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

    /** Todas as fotos do celular, da mais nova para a mais antiga. */
    fun all(ctx: Context): List<Photo> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
        )
        val result = mutableListOf<Photo>()
        ctx.contentResolver.query(
            collection, projection,
            "${MediaStore.Images.Media.RELATIVE_PATH} NOT LIKE ?",
            arrayOf("${Environment.DIRECTORY_PICTURES}/OlittFotos/%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val taken = if (c.isNull(6)) 0L else c.getLong(6)
                result += Photo(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    name = c.getString(1) ?: "foto_$id.jpg",
                    mime = c.getString(2) ?: "image/jpeg",
                    size = c.getLong(3),
                    albumId = c.getString(4) ?: "0",
                    albumTitle = c.getString(5) ?: "Outros",
                    takenAt = if (taken > 0) taken else c.getLong(7) * 1000,
                )
            }
        }
        return result.sortedByDescending { it.takenAt }
    }

    fun albums(photos: List<Photo>): List<Album> =
        photos.groupBy { it.albumId }
            .map { (id, list) -> Album(id, list.first().albumTitle, list) }
            .sortedWith(compareByDescending<Album> { it.title == "Camera" }.thenByDescending { it.photos.size })

    /** Tamanho real do arquivo, ou null se ele não abrir. */
    fun realSize(ctx: Context, photo: Photo): Long? = runCatching {
        ctx.contentResolver.openFileDescriptor(photo.uri, "r")?.use { it.statSize }
    }.getOrNull()?.takeIf { it > 0 }
}
