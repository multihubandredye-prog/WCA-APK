package com.wca.independente

import android.content.Context
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mídias do repositório oficial: a pasta `resources/media` guarda imagens (GIF,
 * PNG), toques (MP3) e vídeos que o aplicativo USA, e este objeto baixa tudo
 * isso para o aparelho (filesDir/media).
 *
 * 18/12, pedido do usuario: nada de mídia dentro do APK ("deixaria o apk muito
 * grande então seria bem melhor realizar o download da mídia"). Quem baixa:
 *
 *  - a instalacao da API (e a reinstalacao), trazendo o que faltar;
 *  - o botao "Baixar midia" do menu, que baixa TUDO de novo -- para o caso de
 *    algum arquivo ter sido apagado sem querer ("vamos supor que sem querer foi
 *    apagado... baixar todas, independente de qual seja").
 *
 * O README.md da pasta do repositorio NAO e' midia: ele so' existe para a pasta
 * nao sumir do Git quando todos os arquivos forem apagados.
 */
object MidiasWca {
    private const val DONO = "multihubandredye-prog/WCA-APK"
    private const val PASTA_REPO = "resources/media"
    private const val LISTA = "https://api.github.com/repos/$DONO/contents/$PASTA_REPO"

    private fun dir(context: Context) = File(context.filesDir, "media")

    /**
     * Baixa TODOS os arquivos de `resources/media` para `filesDir/media` e
     * devolve quantos estao prontos no fim (-1 = nao deu nem para listar).
     *
     * Arquivo ja' baixado com o mesmo tamanho e' pulado; o restante vem de
     * `download_url` (cru do GitHub). Rodar FORA da thread da tela.
     */
    fun baixarTudo(context: Context): Int {
        val lista = runCatching {
            val c = URL(LISTA).openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            val txt = try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
            JSONArray(txt)
        }.getOrNull() ?: return -1
        val alvo = dir(context)
        if (!alvo.isDirectory && !alvo.mkdirs()) return -1
        var prontos = 0
        for (i in 0 until lista.length()) {
            val o = lista.optJSONObject(i) ?: continue
            val nome = o.optString("name")
            if (nome.isBlank() || nome == "README.md") continue
            if (nome.contains('/') || nome.contains('\\') || nome.contains("..")) continue
            val tamanho = o.optLong("size", -1L)
            val f = File(alvo, nome)
            if (f.isFile && f.length() > 0 && (tamanho <= 0 || f.length() == tamanho)) { prontos++; continue }
            val url = o.optString("download_url").ifBlank {
                "https://raw.githubusercontent.com/$DONO/main/$PASTA_REPO/$nome"
            }
            val ok = runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 60000
                val parte = File(alvo, "$nome.part")
                try {
                    c.inputStream.use { ent -> parte.outputStream().use { sai -> ent.copyTo(sai) } }
                } finally { c.disconnect() }
                val deuCerto = parte.length() > 0 && parte.renameTo(f)
                if (!deuCerto) parte.delete()
                deuCerto
            }.getOrDefault(false)
            if (ok) prontos++
        }
        return prontos
    }

    /** A midia ja' baixada, ou null quando falta (quem usa nao mostra nada). */
    fun arquivo(context: Context, nome: String): File? {
        if (nome.contains('/') || nome.contains('\\')) return null
        val f = File(dir(context), nome)
        return if (f.isFile && f.length() > 0) f else null
    }
}
