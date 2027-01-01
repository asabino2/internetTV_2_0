package com.retrotv.directiptv.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

class ContentLoader(private val context: Context) {

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun loadTextFromUrl(
        url: String,
        username: String = "",
        password: String = "",
    ): String = withContext(Dispatchers.IO) {
        val request = buildAuthenticatedRequest(url, username, password)
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Erro HTTP ${response.code} ao baixar $url")
            }
            response.body?.string() ?: throw IOException("Resposta vazia de $url")
        }
    }

    suspend fun loadTextFromUriOrPath(uriOrPath: String): String = withContext(Dispatchers.IO) {
        openLocalStream(uriOrPath).use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
        }
    }

    suspend fun <T> useStreamFromUrl(
        url: String,
        username: String = "",
        password: String = "",
        block: (InputStream) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            val request = buildAuthenticatedRequest(url, username, password)
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Erro HTTP ${response.code} ao baixar $url")
                }
                val body = response.body ?: throw IOException("Resposta vazia de $url")
                body.byteStream().use(block)
            }
        }

    private fun buildAuthenticatedRequest(url: String, username: String, password: String): Request {
        val builder = Request.Builder()
            .url(url.trim())
            .header("User-Agent", DEFAULT_USER_AGENT)
        if (username.isNotBlank() || password.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(username, password))
        }
        return builder.build()
    }

    suspend fun <T> useStreamFromUriOrPath(uriOrPath: String, block: (InputStream) -> T): T =
        withContext(Dispatchers.IO) {
            openLocalStream(uriOrPath).use(block)
        }

    private fun openLocalStream(uriOrPath: String): InputStream {
        val trimmed = uriOrPath.trim()
        return when {
            trimmed.startsWith("content://") -> {
                val uri = Uri.parse(trimmed)
                context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Não foi possível abrir o arquivo selecionado.")
            }
            trimmed.startsWith("file://") -> {
                val path = Uri.parse(trimmed).path
                    ?: throw IOException("Caminho de arquivo inválido: $trimmed")
                FileInputStream(File(path))
            }
            else -> {
                val file = File(trimmed)
                if (!file.exists()) {
                    throw IOException("Arquivo não encontrado: $trimmed")
                }
                FileInputStream(file)
            }
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT = "RetroTV90sIPTV/1.0 (AndroidTV; ExoPlayer)"
    }
}
