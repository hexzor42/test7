package com.messenger.app.data.local

import android.net.Uri
import android.provider.OpenableColumns
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.messenger.app.BuildConfig
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okio.buffer
import java.io.IOException

data class UploadState(val progress: Int = 0, val status: String = "idle", val url: String? = null, val error: String? = null)

class MediaUploadManager(private val context: Context, private val tokenProvider: suspend ()->String?) {

    private val _state = MutableStateFlow(UploadState())
    val state: StateFlow<UploadState> = _state

    fun reset() { _state.value = UploadState() }

    suspend fun uploadFile(uri: Uri, onProgress:(Int)->Unit = {}): String? {
        _state.value = UploadState(0, "uploading")
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val bytes = resolver.openInputStream(uri)?.readBytes() ?: throw IOException("read failed")
var fileName = resolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.contains('.') } 
        if (fileName.isNullOrBlank()) {
            val ext = when { mime == "image/jpeg" -> ".jpg"; mime == "image/png" -> ".png"; mime == "image/webp" -> ".webp"; mime == "video/mp4" -> ".mp4"; mime.startsWith("image") -> ".jpg"; mime.startsWith("video") -> ".mp4"; else -> "" }
            fileName = "file_${System.currentTimeMillis()}$ext"
        }

        val progressBody = ProgressRequestBody(bytes.toRequestBody(mime.toMediaType())) { p -> 
            _state.value = _state.value.copy(progress = p)
            onProgress(p)
        }

        val token = tokenProvider()
        val client = OkHttpClient.Builder().build()
        val reqBody = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, progressBody)
            .build()
        val base = BuildConfig.API_BASE_URL.trimEnd('/')
        val req = Request.Builder()
            .url("$base/api/upload")
            .apply { if (!token.isNullOrBlank()) addHeader("Authorization", "Bearer $token") }
            .post(reqBody).build()

        currentCall = client.newCall(req)
        return try {
            val resp = currentCall!!.execute()
            if (!resp.isSuccessful) throw IOException("upload ${resp.code}")
            val body = resp.body?.string() ?: throw IOException("empty")
            // ожидаем {"url":"/uploads/xxx"}
            val url = Regex("\"url\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
                ?: throw IOException("no url")
            _state.value = UploadState(100, "done", url)
            url
        } catch (e:Exception) {
            _state.value = UploadState(status="error", error=e.message)
            null
        }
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
