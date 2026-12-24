package com.olitt.fotos.server

import android.content.Context
import com.olitt.fotos.Prefs
import com.olitt.fotos.sanitize
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.IHTTPSession
import fi.iki.elonen.NanoHTTPD.Method
import fi.iki.elonen.NanoHTTPD.Response
import org.json.JSONObject

/**
 * API HTTP do celular-servidor (só na rede local):
 *  GET  /ping                         -> identifica o servidor (sem PIN)
 *  GET  /auth                         -> confere o PIN
 *  GET  /has?device=&name=&size=      -> "yes" se a foto já existe
 *  PUT  /upload?device=&name=         -> corpo = bytes da foto
 * Todas, menos /ping, exigem o cabeçalho X-Olitt-Pin.
 */
class PhotoServer(private val ctx: Context, port: Int) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response =
        try {
            route(session)
        } catch (e: Exception) {
            text(Response.Status.INTERNAL_ERROR, e.message ?: "Erro no servidor")
        }

    private fun route(s: IHTTPSession): Response {
        if (s.uri == "/ping") {
            val body = JSONObject()
                .put("app", "olitt-fotos")
                .put("name", Prefs.deviceName(ctx))
                .put("version", 1)
                .toString()
            return NanoHTTPD.newFixedLengthResponse(Response.Status.OK, "application/json", body)
        }

        if (s.headers["x-olitt-pin"] != Prefs.serverPin(ctx)) {
            return text(Response.Status.UNAUTHORIZED, "PIN incorreto")
        }

        val params = s.parameters
        val device = sanitize(params["device"]?.firstOrNull() ?: "")
        val name = sanitize(params["name"]?.firstOrNull() ?: "")

        return when (s.uri) {
            "/auth" -> text(Response.Status.OK, "ok")

            "/has" -> {
                val size = params["size"]?.firstOrNull()?.toLongOrNull() ?: -1L
                text(Response.Status.OK, if (PhotoStore.exists(ctx, device, name, size)) "yes" else "no")
            }

            "/upload" -> {
                if (s.method != Method.PUT && s.method != Method.POST) {
                    return text(Response.Status.METHOD_NOT_ALLOWED, "Use PUT")
                }
                val length = s.headers["content-length"]?.toLongOrNull()
                    ?: return text(Response.Status.BAD_REQUEST, "Faltou o tamanho do arquivo")
                val mime = s.headers["content-type"]?.substringBefore(';')?.trim()?.ifBlank { null } ?: "image/jpeg"
                if (!mime.startsWith("image/")) {
                    return text(Response.Status.UNSUPPORTED_MEDIA_TYPE, "Só fotos por enquanto")
                }
                PhotoStore.save(ctx, device, name, mime, length, s.inputStream)
                ServerService.onPhotoReceived()
                text(Response.Status.OK, "salvo")
            }

            else -> text(Response.Status.NOT_FOUND, "Não encontrado")
        }
    }

    private fun text(status: Response.Status, msg: String): Response =
        NanoHTTPD.newFixedLengthResponse(status, "text/plain; charset=utf-8", msg)
}
