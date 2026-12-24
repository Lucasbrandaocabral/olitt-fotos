package com.olitt.fotos.client

import android.content.Context
import com.olitt.fotos.photoKey
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class PinException : IOException("PIN recusado pelo servidor")

/** Conversa com o celular-servidor pela rede local. */
object Api {
    private const val PIN_HEADER = "X-Olitt-Pin"

    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.MINUTES)
        .build()

    private fun base(host: String, port: Int): HttpUrl {
        val h = if (host.contains(':')) "[${host.replace("%", "%25")}]" else host
        return "http://$h:$port/".toHttpUrl()
    }

    /** Retorna o nome do servidor se for um Olitt Fotos, ou null. */
    fun ping(host: String, port: Int): String? = runCatching {
        val url = base(host, port).newBuilder().addPathSegment("ping").build()
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return@use null
            val json = JSONObject(r.body?.string() ?: return@use null)
            if (json.optString("app") != "olitt-fotos") null else json.optString("name", "Servidor")
        }
    }.getOrNull()

    fun checkPin(host: String, port: Int, pin: String): Boolean = runCatching {
        val url = base(host, port).newBuilder().addPathSegment("auth").build()
        http.newCall(Request.Builder().url(url).header(PIN_HEADER, pin).build()).execute().use { it.isSuccessful }
    }.getOrDefault(false)

    /** Chaves de tudo que o servidor tem guardado deste celular. */
    fun savedKeys(host: String, port: Int, pin: String, device: String): Set<String> {
        val url = base(host, port).newBuilder().addPathSegment("list").addQueryParameter("device", device).build()
        http.newCall(Request.Builder().url(url).header(PIN_HEADER, pin).build()).execute().use { r ->
            if (r.code == 401) throw PinException()
            if (!r.isSuccessful) throw IOException("Servidor respondeu ${r.code}")
            val rows = JSONArray(r.body?.string() ?: throw IOException("Resposta vazia"))
            return (0 until rows.length()).mapTo(HashSet()) { i ->
                val row = rows.getJSONArray(i)
                photoKey(row.getString(0), row.getString(1), row.getLong(2))
            }
        }
    }

    fun has(host: String, port: Int, pin: String, device: String, photo: Photo): Boolean {
        val url = base(host, port).newBuilder()
            .addPathSegment("has")
            .addQueryParameter("device", device)
            .addQueryParameter("album", photo.album)
            .addQueryParameter("name", photo.name)
            .addQueryParameter("size", photo.size.toString())
            .build()
        http.newCall(Request.Builder().url(url).header(PIN_HEADER, pin).build()).execute().use { r ->
            if (r.code == 401) throw PinException()
            if (!r.isSuccessful) throw IOException("Servidor respondeu ${r.code}")
            return r.body?.string()?.trim() == "yes"
        }
    }

    fun upload(ctx: Context, host: String, port: Int, pin: String, device: String, photo: Photo) {
        val url = base(host, port).newBuilder()
            .addPathSegment("upload")
            .addQueryParameter("device", device)
            .addQueryParameter("album", photo.album)
            .addQueryParameter("name", photo.name)
            .build()
        val body = object : RequestBody() {
            override fun contentType(): MediaType? = photo.mime.toMediaTypeOrNull()
            override fun contentLength(): Long = photo.size
            override fun writeTo(sink: BufferedSink) {
                val input = ctx.contentResolver.openInputStream(photo.readUri(ctx))
                    ?: throw IOException("Não consegui abrir ${photo.name}")
                input.use { sink.writeAll(it.source()) }
            }
        }
        val request = Request.Builder().url(url).header(PIN_HEADER, pin).put(body).build()
        http.newCall(request).execute().use { r ->
            if (r.code == 401) throw PinException()
            if (!r.isSuccessful) throw IOException("Servidor respondeu ${r.code}: ${r.body?.string()}")
        }
    }
}
