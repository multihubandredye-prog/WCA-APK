package com.wca.independente

import android.content.Context
import android.graphics.BitmapFactory
import android.util.AtomicFile
import java.io.File
import java.security.MessageDigest

/** Cache privado persistente por número; nunca substitui a foto personalizada. */
object AvatarCache {
    private fun file(context: Context, phone: String): File {
        require(phone.matches(Regex("[0-9]{7,15}")))
        val hash = MessageDigest.getInstance("SHA-256").digest(phone.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
        return File(context.filesDir, "avatar-principal-$hash.img")
    }
    fun ler(context: Context, phone: String): android.graphics.Bitmap? = runCatching {
        val f = file(context, phone); if (!f.isFile || f.length() !in 1..2_000_000) null else BitmapFactory.decodeFile(f.absolutePath)
    }.getOrNull()
    fun salvar(context: Context, phone: String, bytes: ByteArray) {
        require(bytes.size in 1..2_000_000)
        val atomic = AtomicFile(file(context, phone)); val out = atomic.startWrite()
        try { out.write(bytes); atomic.finishWrite(out) } catch (e: Exception) { atomic.failWrite(out); throw e }
    }
}
