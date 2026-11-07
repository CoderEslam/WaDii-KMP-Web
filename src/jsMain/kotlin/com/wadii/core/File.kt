package com.wadii.core

import kotlinx.coroutines.suspendCancellableCoroutine
import org.w3c.files.File

/** A picked file ready for a multipart upload: bytes plus the real name and MIME type the server validates. */
class UploadFile(val bytes: ByteArray, val name: String, val type: String) {
    /** Extension derived from the MIME type first (what the server checks), then from the file name. */
    val extension: String
        get() = when (type.lowercase()) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "application/pdf" -> "pdf"
            else -> name.substringAfterLast('.', "jpg").lowercase()
        }
}

suspend fun File.readBytes(): ByteArray = suspendCancellableCoroutine { cont ->
    val reader = org.w3c.files.FileReader()
    reader.onload = {
        val buffer = reader.result as org.khronos.webgl.ArrayBuffer
        val array = org.khronos.webgl.Int8Array(buffer).asDynamic()
        val length = array.length as Int
        cont.resumeWith(Result.success(ByteArray(length) { i -> array[i] as Byte }))
        Unit
    }
    reader.onerror = { cont.resumeWith(Result.success(ByteArray(0))); Unit }
    reader.readAsArrayBuffer(this)
}

suspend fun File.toUpload(): UploadFile = UploadFile(readBytes(), name, type.ifBlank { "image/jpeg" })
