package com.wca.independente.receiver

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import com.wca.independente.Preparacao
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Pequena cópia privada, apenas a partir de mídias locais da API do WCA. */
object MiniaturasReceiver {
    private fun dir(context: Context) = File(context.filesDir, "receiver/miniaturas")
    /**
     * Miniaturas feitas SOB DEMANDA para os cartões do Flash.
     *
     * Ficam separadas do histórico de propósito: a limpeza do histórico apaga
     * tudo o que não está na lista dele, e a prévia do Flash sumiria no evento
     * seguinte. Aqui a poda é por quantidade (as mais novas ficam).
     */
    private fun dirFlash(context: Context) = File(context.filesDir, "receiver/miniaturas-flash")
    private const val FLASH_MAX = 40

    fun criar(context: Context, event: JSONObject): String? = runCatching {
        val payload = event.optJSONObject("dados")?.optJSONObject("body")?.optJSONObject("Payload") ?: return null
        val keys = listOf("Image", "Video", "VideoNote", "Sticker")
        val key = keys.firstOrNull { payload.has(it) } ?: return null
        val raw = payload.opt(key)
        val path = if (raw is JSONObject) raw.optString("Path") else raw as? String ?: return null
        if (path.isBlank() || path.length > 4096) return null
        val root = File(Preparacao.raiz(context), "wca-runtime/statics/media").canonicalFile
        val source = (if (File(path).isAbsolute) File(path) else File(Preparacao.raiz(context), "wca-runtime/$path")).canonicalFile
        if (!source.path.startsWith(root.path + File.separator) || !source.isFile || source.length() !in 1..100_000_000L) return null
        gerar(context, source, key == "Video" || key == "VideoNote", flash = false)
    }.getOrNull()

    /**
     * Gera a miniatura a partir de um arquivo já validado.
     *
     * Usado pelo histórico (mídia sob `wca-runtime/statics/media`) e pelo Flash,
     * que resolve o caminho por conta própria quando o histórico não gerou a
     * dele -- era esse o motivo de o cartão aparecer sem prévia em alguns eventos.
     */
    fun gerar(context: Context, source: File, video: Boolean, flash: Boolean): String? = runCatching {
        if (!source.isFile || source.length() !in 1..100_000_000L) return null
        val bitmap = if (video) {
            val retriever = MediaMetadataRetriever()
            try { retriever.setDataSource(source.absolutePath); retriever.getFrameAtTime(0) } finally { retriever.release() }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.absolutePath,bounds)
            if (bounds.outWidth !in 1..12000 || bounds.outHeight !in 1..12000) return null
            // 512 e nao 256: o cartao do Flash mostra a previa com o dobro do
            // tamanho de antes e ampliava uma miniatura de 256 px -- era ela que
            // aparecia embacada no print de 09/12 (11:34). 512 px em JPEG continua
            // pequeno (dezenas de KB) e cobre a previa em qualquer densidade.
            var sample=1; while (bounds.outWidth/sample > 512 || bounds.outHeight/sample > 512) sample *= 2
            BitmapFactory.decodeFile(source.absolutePath, BitmapFactory.Options().apply { inSampleSize=sample })
        } ?: return null
        try {
            val scale = minOf(1f, 512f / maxOf(bitmap.width, bitmap.height)); val scaled = Bitmap.createScaledBitmap(bitmap,(bitmap.width*scale).toInt().coerceAtLeast(1),(bitmap.height*scale).toInt().coerceAtLeast(1),true)
            try {
                val folder=if (flash) dirFlash(context) else dir(context)
                check(folder.isDirectory || folder.mkdirs()); val id=UUID.randomUUID().toString()+".jpg"; val f=File(folder,id)
                f.outputStream().use { check(scaled.compress(Bitmap.CompressFormat.JPEG,88,it)) }
                if (flash) podarFlash(context)
                id
            } finally { if (scaled !== bitmap) scaled.recycle() }
        } finally { bitmap.recycle() }
    }.getOrNull()

    /** Mantém só as [FLASH_MAX] miniaturas mais novas do Flash. */
    private fun podarFlash(context: Context) {
        runCatching {
            dirFlash(context).listFiles()?.filter { it.isFile && it.name.matches(Regex("[0-9a-f-]{36}\\.jpg")) }
                ?.sortedByDescending { it.lastModified() }?.drop(FLASH_MAX)?.forEach { it.delete() }
        }
    }

    /** Caminho da miniatura, procurando também na pasta do Flash. */
    fun arquivo(context: Context, id: String): File? {
        if (!id.matches(Regex("[0-9a-f-]{36}\\.jpg"))) return null
        for (f in listOf(File(dir(context), id), File(dirFlash(context), id))) {
            if (f.isFile && f.length() in 1..200_000) return f
        }
        return null
    }

    /**
     * Miniatura em base64. Usado por quem transporta o histórico como JSON.
     *
     * A aba RECEBIMENTOS NÃO usa mais isto: ela recebe o caminho do arquivo e
     * deixa o WebView carregar com `allowFileAccess` + `file://`. Em base64, 5.000
     * eventos com foto davam centenas de MB de texto para dentro do WebView.
     */
    fun ler(context: Context, id: String): String? = runCatching {
        val f = arquivo(context, id) ?: return null
        "data:image/jpeg;base64,"+android.util.Base64.encodeToString(f.readBytes(),android.util.Base64.NO_WRAP)
    }.getOrNull()
    fun limpar(context: Context, ids: Set<String>) { dir(context).listFiles()?.filter { it.isFile && it.name.matches(Regex("[0-9a-f-]{36}\\.jpg")) && it.name !in ids }?.forEach { it.delete() } }
}
