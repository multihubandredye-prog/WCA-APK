package com.wca.independente

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mídias do repositório oficial (`resources/media`), organizadas por tipo:
 * `images/`, `audio/` e `video/`. Nada disso entra no APK ("deixaria o apk muito
 * grande então seria bem melhor realizar o download da mídia" -- 18/12); quem
 * baixa para `filesDir/media` são:
 *
 *  - a instalacao da API (com progresso, logo apos os binarios);
 *  - a abertura do app (detecta arquivo novo no repositorio sozinha);
 *  - o botao "Baixar midia" do menu (baixa TUDO de novo, com progresso).
 *
 * A lista vem da arvore do GitHub (detecta arquivo novo sem mudar codigo) e, se
 * a API estiver bloqueada, cai no `lista.txt` da propria pasta. O README.md e o
 * lista.txt nao sao midia: seguram a pasta e o mapa no repositorio.
 */
object MidiasWca {
    private const val DONO = "multihubandredye-prog/WCA-APK"
    // Onde as midias ESTAO no repositorio, em ordem de preferencia. Os dois
    // caminhos valem: a pasta de verdade hoje e' android-wca/resources/media,
    // e se alguem subir em resources/media na raiz tambem pega.
    private val RAIZES = listOf("android-wca/resources/media", "resources/media")
    private const val ARVORE = "https://api.github.com/repos/$DONO/git/trees/main?recursive=1"
    private fun reservaDe(raiz: String) = "https://raw.githubusercontent.com/$DONO/main/$raiz/lista.txt"
    private fun cruDe(raiz: String, relativo: String) = "https://raw.githubusercontent.com/$DONO/main/$raiz/$relativo"
    // O GitHub RECUSA chamada sem User-Agent -- era isso que derrubava o download.
    private const val AGENTE = "WCA-App"

    private fun dir(context: Context) = File(context.filesDir, "media")

    private fun http(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000; readTimeout = 60000
            setRequestProperty("User-Agent", AGENTE)
            setRequestProperty("Accept", "application/vnd.github+json")
        }

    private fun util(relativo: String): Boolean =
        relativo.isBlank() || relativo == "README.md" || relativo == "lista.txt" ||
            relativo.endsWith(".gitkeep") || relativo.endsWith(".part")

    private fun caminhoSeguro(relativo: String): Boolean =
        relativo.isNotBlank() && !relativo.startsWith("/") && !relativo.contains("..") &&
            !relativo.contains("\\") && relativo.count { it == '/' } <= 1

    /** Caminhos (relativos a pasta das midias) de todas as midias do repositorio. */
    private fun listar(): List<String> {
        val daArvore = runCatching {
            val c = http(ARVORE)
            val txt = try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
            val arvore = JSONObject(txt).optJSONArray("tree") ?: JSONArray()
            (0 until arvore.length()).mapNotNull { i ->
                val o = arvore.optJSONObject(i) ?: return@mapNotNull null
                val caminho = o.optString("path")
                if (o.optString("type") != "blob") return@mapNotNull null
                val raiz = RAIZES.firstOrNull { caminho.startsWith("$it/") } ?: return@mapNotNull null
                val relativo = caminho.removePrefix("$raiz/")
                if (util(relativo)) null else relativo
            }.distinct()
        }.getOrDefault(emptyList())
        if (daArvore.isNotEmpty()) return daArvore
        return runCatching {
            val txt = RAIZES.firstNotNullOfOrNull { raiz ->
                runCatching {
                    val c = http(reservaDe(raiz))
                    try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
                }.getOrNull()
            } ?: ""
            txt.lines().map { it.trim() }.filter { it.isNotEmpty() && !util(it) }.distinct()
        }.getOrDefault(emptyList())
    }

    /**
     * Baixa TODAS as midias para `filesDir/media` (mesmas subpastas) e devolve
     * quantas estao prontas no fim (-1 = nao deu nem para listar). Arquivo ja'
     * baixado e' pulado. [progresso] recebe o texto pronto e a porcentagem.
     * Rodar FORA da thread da tela.
     */
    fun baixarTudo(context: Context, progresso: ((String, Int) -> Unit)? = null): Int {
        val lista = listar()
        if (lista.isEmpty()) return -1
        val alvo = dir(context)
        if (!alvo.isDirectory && !alvo.mkdirs()) return -1
        var prontos = 0
        var indice = 0
        for (relativo in lista) {
            indice++
            if (!caminhoSeguro(relativo)) continue
            val f = File(alvo, relativo)
            f.parentFile?.mkdirs()
            if (f.isFile && f.length() > 0) { prontos++; continue }
            progresso?.invoke(
                IdiomaWca.t(context, "Baixando {a} de {b}").replace("{a}", "$indice").replace("{b}", "${lista.size}"),
                indice * 100 / lista.size)
            val ok = RAIZES.any { raiz ->
                runCatching {
                    val c = http(cruDe(raiz, relativo))
                    val parte = File(alvo, "$relativo.part")
                    try {
                        c.inputStream.use { ent -> parte.outputStream().use { sai -> ent.copyTo(sai) } }
                    } finally { c.disconnect() }
                    val deuCerto = parte.length() > 0 && parte.renameTo(f)
                    if (!deuCerto) parte.delete()
                    deuCerto
                }.getOrDefault(false)
            }
            if (ok) prontos++
        }
        return prontos
    }

    /** A midia ja' baixada ("images/robot-ok.gif", "audio/click-sound.mp3"...), ou null. */
    fun arquivo(context: Context, relativo: String): File? {
        if (!caminhoSeguro(relativo)) return null
        val f = File(dir(context), relativo)
        return if (f.isFile && f.length() > 0) f else null
    }

    /** Os toques de clique baixados (pasta audio/), em ordem de nome. */
    fun sons(context: Context): List<File> {
        val pasta = File(dir(context), "audio")
        return pasta.listFiles()
            ?.filter { it.isFile && it.length() > 0 && it.name.endsWith(".mp3") }
            ?.sortedBy { it.name } ?: emptyList()
    }
}
