package com.messenger.app.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import com.messenger.app.BuildConfig
import okhttp3.*
import okio.buffer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UploadState(val progress: Int = 0, val status: String = "idle", val url: String? = null, val error: String? = null)

class MediaUploadManager(private val context: Context, private val tokenProvider: suspend ()->String?) {

    private val _state = MutableStateFlow(UploadState())
    val state: StateFlow<UploadState> = _state

    fun reset() { _state.value = UploadState() }

    // Основной метод — поддерживает сжатие и проверку лимитов с сервера (по умолчанию 100 МБ per TZ 2.03)
    suspend fun uploadFile(uri: Uri, withoutCompression: Boolean = false, onProgress:(Int)->Unit = {}): String? = withContext(Dispatchers.IO) {
        _state.value = UploadState(0, "uploading")
        try {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: "application/octet-stream"
            var displayName = resolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
            } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.contains('.') }
            if (displayName.isNullOrBlank()) {
                val ext = when {
                    mime == "image/jpeg" -> ".jpg"
                    mime == "image/png" -> ".png"
                    mime == "image/webp" -> ".webp"
                    mime == "video/mp4" -> ".mp4"
                    mime.startsWith("image") -> ".jpg"
                    mime.startsWith("video") -> ".mp4"
                    else -> ""
                }
                displayName = "file_${System.currentTimeMillis()}$ext"
            }

            // Проверка лимита с сервера (если есть) — пока дефолт 100 МБ
            val serverLimit = fetchServerLimit() // bytes
            // Для неизвестного размера проверяем при копировании

            // Пробуем сжать изображение (TZ 2.06: убрать GPS, 2048px)
            val compressedFile = ImageCompressor.compressIfNeeded(context, uri, withoutCompression)
            val fileToUpload: File
            val fileMime: String
            if (compressedFile != null && compressedFile.exists()) {
                fileToUpload = compressedFile
                fileMime = if (mime == "image/png") "image/png" else "image/jpeg"
            } else {
                // Копируем URI в приватное хранилище (TZ 2.08) для надёжности при обрыве
                // Проверяем свободное место
                val stat = StatFs(context.cacheDir.absolutePath)
                if (stat.availableBytes < 20 * 1024 * 1024) {
                    throw IOException("Недостаточно места на устройстве")
                }
                // Сначала пробуем скопировать поток и замерить размер
                val tmp = File(context.cacheDir, "upload_${System.currentTimeMillis()}_${displayName}")
                resolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { out ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            total += read
                            if (total > serverLimit) {
                                tmp.delete()
                                throw IOException("Файл превышает лимит ${serverLimit / (1024*1024)} МБ: $displayName")
                            }
                            out.write(buffer, 0, read)
                        }
                    }
                } ?: throw IOException("Не удалось прочитать файл")
                if (tmp.length() == 0L) {
                    tmp.delete()
                    throw IOException("Пустой файл")
                }
                if (tmp.length() > serverLimit) {
                    tmp.delete()
                    throw IOException("Файл превышает лимит ${serverLimit / (1024*1024)} МБ")
                }
                fileToUpload = tmp
                fileMime = mime
            }

            val progressBody = ProgressRequestBody(fileToUpload.asRequestBody(fileMime.toMediaType())) { p ->
                _state.value = _state.value.copy(progress = p)
                onProgress(p)
            }

            val token = tokenProvider()
            val client = OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .build()
            val reqBody = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("file", displayName, progressBody)
                .build()
            val base = BuildConfig.API_BASE_URL.trimEnd('/')
            val req = Request.Builder()
                .url("$base/api/upload")
                .apply { if (!token.isNullOrBlank()) addHeader("Authorization", "Bearer $token") }
                .post(reqBody).build()

            currentCall = client.newCall(req)
            val resp = currentCall!!.execute()
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string() ?: ""
                throw IOException("Сервер: ${resp.code} $errBody")
            }
            val body = resp.body?.string() ?: throw IOException("Пустой ответ сервера")
            val url = Regex("\"url\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
                ?: throw IOException("Сервер не вернул url")
            _state.value = UploadState(100, "done", url)
            // удаляем временный compressed файл
            try { if (compressedFile != null) compressedFile.delete() } catch(_:Exception){}
            try { if (fileToUpload != compressedFile) fileToUpload.delete() } catch(_:Exception){}
            url
        } catch (e: Exception) {
            if (e is IOException && e.message?.contains("Canceled") == true) {
                _state.value = UploadState(status="canceled", error="Отменено")
            } else {
                _state.value = UploadState(status="error", error=e.message ?: "Ошибка загрузки")
            }
            null
        }
    }

    // Заглушка: лимит с сервера, можно расширить /api/config
    private suspend fun fetchServerLimit(): Long {
        // TZ 2.03: до 100 МБ каждый, получать с сервера — пока 100 МБ дефолт, на сервере подняли до 100
        return 100L * 1024 * 1024
    }

    private var currentCall: Call? = null
    fun cancel() {
        try { currentCall?.cancel() } catch(_:Exception){}
        _state.value = _state.value.copy(status="canceled")
    }
}

class ProgressRequestBody(private val delegate: RequestBody, private val onProgress:(Int)->Unit): RequestBody() {
    override fun contentType() = delegate.contentType()
    override fun contentLength() = delegate.contentLength()
    override fun writeTo(sink: okio.BufferedSink) {
        val counting = object: okio.ForwardingSink(sink) {
            var written = 0L
            override fun write(source: okio.Buffer, byteCount: Long) {
                super.write(source, byteCount)
                written += byteCount
                val total = contentLength()
                if (total > 0) onProgress(((written*100)/total).toInt())
            }
        }
        delegate.writeTo(counting.buffer())
    }
}
