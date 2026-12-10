package com.wca.independente.tarefas

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import com.wca.independente.ApiLocal
import org.json.JSONObject
import java.net.URL

/**
 * Fotos de perfil do WhatsApp na agenda do Android.
 *
 * É o equivalente nativo das tres tarefas da referencia (029, 030 e 031):
 *   029-adicionarAvatarAgenda -> atualizar (todas ou so as sem foto)
 *   030-removerAvatarAgenda   -> limpar as fotos gravadas
 *   031-obterAvatar           -> consultar a foto de UM numero e devolver a URL
 *
 * Diferencas propositais em relacao aos scripts do Tasker:
 *  - a foto vem de /user/avatar e é gravada na conta crua do contato (DATA15), que é o
 *    metodo que o Android mantém sincronizado; nada de arquivo temporario no cartao;
 *  - a agenda nao é tocada fora do processo de trabalho nem em paralelo;
 *  - permissao de leitura/escrita da agenda é exigida antes de qualquer coisa.
 */
object AgendaContatos {
    const val PERMISSAO_LER = Manifest.permission.READ_CONTACTS
    const val PERMISSAO_ESCREVER = Manifest.permission.WRITE_CONTACTS

    /** Numero maximo de contatos por execucao: a agenda do aparelho pode ser enorme. */
    const val LIMITE_CONTATOS = 2000

    /** Codigo do pedido de permissao, respondido em MainActivity.onRequestPermissionsResult. */
    const val PEDIDO_AGENDA = 10139

    fun permitida(c: Context): Boolean =
        c.checkSelfPermission(PERMISSAO_LER) == PackageManager.PERMISSION_GRANTED &&
            c.checkSelfPermission(PERMISSAO_ESCREVER) == PackageManager.PERMISSION_GRANTED

    /** Mensagem pronta para a tela; vazia quando esta tudo certo. */
    fun aviso(c: Context): String =
        if (permitida(c)) "" else "Permita o acesso aos contatos para atualizar as fotos da agenda."

    @Volatile private var cacheUsada: Pair<Long, Boolean>? = null

    /** O aviso da tela inicial só aparece quando alguma tarefa mexe nas fotos da agenda. */
    fun usadaEmAlgumPerfil(c: Context): Boolean = runCatching {
        val arquivo = java.io.File(java.io.File(c.filesDir, "tarefas"), "fluxos.json")
        val marca = if (arquivo.isFile) arquivo.lastModified() else -1L
        val anterior = cacheUsada
        if (anterior != null && anterior.first == marca) anterior.second
        else {
            val texto = ArmazenamentoFluxos.listar(c)
            val achou = temAcaoDeAgenda(org.json.JSONObject(texto))
            cacheUsada = marca to achou
            achou
        }
    }.getOrDefault(false)

    private fun temAcaoDeAgenda(raiz: JSONObject): Boolean {
        val fluxos = raiz.optJSONArray("fluxos") ?: return false
        for (i in 0 until fluxos.length()) {
            val etapas = fluxos.optJSONObject(i)?.optJSONArray("etapas") ?: continue
            for (j in 0 until etapas.length()) {
                val acoes = etapas.optJSONObject(j)?.optJSONArray("acoes") ?: continue
                for (k in 0 until acoes.length()) {
                    val tipo = acoes.optJSONObject(k)?.optString("tipo") ?: continue
                    if (tipo == "ADICIONAR_AVATAR_AGENDA" || tipo == "REMOVER_AVATAR_AGENDA") return true
                }
            }
        }
        return false
    }


    private class Contato(val id: Long, val nome: String, val numeros: List<String>)

    /** Todas as variacoes que o numero pode ter no WhatsApp (com e sem o nono digito). */
    internal fun variacoesNumero(bruto: String): List<String> {
        var limpo = bruto.replace(Regex("[^0-9]"), "")
        if (limpo.isEmpty()) return emptyList()
        // Prefixo interurbano (0 + DDD) e DDD local antes do 55.
        if (limpo.startsWith("0") && limpo.length >= 11) {
            limpo = when {
                limpo.substring(0, 3).matches(Regex("0[0-9]{2}")) -> limpo.substring(3)
                limpo.substring(0, 4).matches(Regex("0[0-9]{3}")) -> limpo.substring(4)
                else -> limpo.substring(1)
            }
        }
        if (!limpo.startsWith("55") && (limpo.length == 10 || limpo.length == 11)) limpo = "55" + limpo
        val saida = LinkedHashSet<String>()
        if (limpo.startsWith("55") && limpo.length >= 12) {
            val resto = limpo.substring(2)
            val ddd = resto.substring(0, 2)
            val numero = resto.substring(2)
            when (numero.length) {
                8 -> { saida.add("55" + ddd + numero); saida.add("55" + ddd + "9" + numero) }
                9 -> { saida.add("55" + ddd + numero.substring(1)); saida.add("55" + ddd + numero) }
                else -> saida.add(limpo)
            }
        } else saida.add(limpo)
        return saida.toList()
    }

    /**
     * Nome salvo na agenda para um numero (vazio se nao ha contato ou se a permissao
     * nao foi dada). Usado quando o aviso chega sem nome -- e o caso da chamada, que
     * traz o numero mas nao o FromName (teste do usuario em 10/12, 14:04).
     *
     * Uma consulta por variante do numero (com e sem o 55, com e sem o nono digito),
     * paramos na primeira que acha, pelo caminho que a propria referencia do Android
     * documenta para identificador de chamada: PhoneLookup com o numero no URI. Resultado
     * guardado por um minuto -- varrer a agenda a cada evento acrescentaria exatamente o
     * atraso que o usuario pediu para tirar.
     */
    @Volatile private var ultimoNome: Pair<String, String>? = null
    @Volatile private var ultimoNomeEm = 0L

    fun nome(c: Context, numero: String): String {
        val bruto = numero.trim()
        if (bruto.isEmpty()) return ""
        val agora = android.os.SystemClock.elapsedRealtime()
        val guardado = ultimoNome
        if (guardado != null && guardado.first == bruto && agora - ultimoNomeEm < 60_000L) return guardado.second
        var saida = ""
        // O exemplo oficial da referencia Android: PhoneLookup com o numero codificado no URI.
        // Casa com o numero como o contato salvou (com ou sem 55, com ou sem o nono digito),
        // e e' a consulta otimizada para identificador de chamada -- exatamente o caso daqui.
        for (variacao in variacoesNumero(bruto)) {
            val uri = android.net.Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI, android.net.Uri.encode(variacao))
            val cursor = runCatching {
                c.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                    null, null, null)
            }.getOrNull() ?: continue
            cursor.use { if (it.moveToNext()) saida = it.getString(0) ?: "" }
            if (saida.isNotEmpty()) break
        }
        ultimoNome = bruto to saida
        ultimoNomeEm = agora
        return saida
    }

    /** Consulta a API uma vez por variacao ate achar a foto. Devolve a URL ou vazio. */
    private fun urlDoAvatar(c: Context, dispositivo: String, numero: String): String {
        for (variacao in variacoesNumero(numero)) {
            val resposta = runCatching {
                ApiLocal.requisicao(c,"GET", "/user/avatar?phone=$variacao&is_preview=false&is_community=false",
                    dispositivo, null)
            }.getOrNull() ?: continue
            if (resposta.optString("code") == "SUCCESS") {
                val url = resposta.optJSONObject("results")?.optString("url").orEmpty()
                if (url.isNotBlank()) return url
            }
        }
        return ""
    }

    /** Leitura da agenda: id, nome, numeros e se ja tem foto. */
    private fun contatos(c: Context): List<Contato> {
        val saida = ArrayList<Contato>()
        val cursor = c.contentResolver.query(ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME,
                ContactsContract.Contacts.HAS_PHONE_NUMBER),
            null, null, ContactsContract.Contacts.DISPLAY_NAME + " ASC") ?: return saida
        cursor.use { cr ->
            while (cr.moveToNext() && saida.size < LIMITE_CONTATOS) {
                if (cr.getInt(2) <= 0) continue
                val id = cr.getLong(0)
                val nome = cr.getString(1) ?: ""
                saida.add(Contato(id, nome, numerosDe(c.contentResolver, id)))
            }
        }
        return saida
    }

    private fun numerosDe(resolver: ContentResolver, idContato: Long): List<String> {
        val numeros = ArrayList<String>()
        val cursor = resolver.query(CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(CommonDataKinds.Phone.NUMBER),
            CommonDataKinds.Phone.CONTACT_ID + " = ?", arrayOf(idContato.toString()), null) ?: return numeros
        cursor.use { cr -> while (cr.moveToNext()) numeros.add(cr.getString(0) ?: "") }
        return numeros.filter { it.isNotBlank() }
    }

    /** Conta crua usada para gravar a foto; null quando o contato só existe no agregado. */
    private fun contaCrua(resolver: ContentResolver, idContato: Long): Long? {
        val cursor = resolver.query(ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            ContactsContract.RawContacts.CONTACT_ID + " = ?", arrayOf(idContato.toString()), null) ?: return null
        cursor.use { cr -> if (cr.moveToFirst()) return cr.getLong(0) }
        return null
    }

    private fun jaTemFoto(resolver: ContentResolver, idContato: Long): Boolean {
        val cursor = resolver.query(ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID),
            ContactsContract.Data.CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + "=?",
            arrayOf(idContato.toString(), CommonDataKinds.Photo.CONTENT_ITEM_TYPE), null) ?: return false
        cursor.use { cr -> return cr.moveToFirst() }
        return false
    }

    private fun baixarImagem(url: String): ByteArray? = runCatching {
        URL(url).openConnection().apply {
            connectTimeout = 8000; readTimeout = 15000
            setRequestProperty("Accept", "image/*")
        }.getInputStream().use { it.readBytes().takeIf { b -> b.isNotEmpty() } }
    }.getOrNull()

    /** Grava a foto na conta crua. DATA15 é o campo que o Android sincroniza. */
    private fun gravarFoto(resolver: ContentResolver, idContato: Long, bytes: ByteArray): Boolean {
        val cru = contaCrua(resolver, idContato) ?: return false
        val valores = ContentValues().apply {
            put(ContactsContract.Data.RAW_CONTACT_ID, cru)
            put(ContactsContract.Data.MIMETYPE, CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
            put(CommonDataKinds.Photo.PHOTO, bytes)
        }
        val endereco = ContactsContract.Data.CONTENT_URI
        val existente = resolver.query(endereco, arrayOf(ContactsContract.Data._ID),
            ContactsContract.Data.RAW_CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + "=?",
            arrayOf(cru.toString(), CommonDataKinds.Photo.CONTENT_ITEM_TYPE), null)
        val idFoto = existente?.use { cr -> if (cr.moveToFirst()) cr.getLong(0) else null }
        return runCatching {
            if (idFoto != null) resolver.update(ContentUris.withAppendedId(endereco, idFoto), valores, null, null) > 0
            else resolver.insert(endereco, valores) != null
        }.getOrDefault(false)
    }

    /**
     * 029-adicionarAvatarAgenda: atualiza as fotos dos contatos da agenda.
     * [somenteSemFoto] = true atualiza só quem ainda nao tem (equivalente ao update_mode).
     */
    fun atualizar(c: Context, dispositivo: String, somenteSemFoto: Boolean,
                  aoMudar: (String) -> Unit = {}): String {
        val resolver = c.contentResolver
        var atualizados = 0; var pulados = 0; var semFoto = 0
        val lista = contatos(c)
        aoMudar("Contatos: ${lista.size}")
        for ((indice, contato) in lista.withIndex()) {
            // O nome vai junto para a tela mostrar QUEM esta sendo processado, com a
            // posicao. Antes so saia "Enviando..." e a janela parecia travada.
            aoMudar("contato|${indice + 1}/${lista.size}|${contato.nome}|processando")
            if (somenteSemFoto && jaTemFoto(resolver, contato.id)) {
                pulados++
                aoMudar("contato|${indice + 1}/${lista.size}|${contato.nome}|pulou")
                continue
            }
            var gravou = false
            for (numero in contato.numeros) {
                val url = urlDoAvatar(c, dispositivo, numero)
                if (url.isBlank()) continue
                val bytes = baixarImagem(url) ?: continue
                if (gravarFoto(resolver, contato.id, bytes)) { gravou = true; break }
            }
            if (gravou) atualizados++
            else semFoto++
            aoMudar("contato|${indice + 1}/${lista.size}|${contato.nome}|${if (gravou) "ok" else "sem_foto"}")
        }
        return JSONObject()
            .put("status", "success")
            .put("total_contatos", lista.size)
            .put("atualizados", atualizados)
            .put("pulados", pulados)
            .put("sem_foto", semFoto)
            .put("limitados", if (lista.size >= LIMITE_CONTATOS) LIMITE_CONTATOS else 0)
            .toString()
    }

    /** 030-removerAvatarAgenda: apaga a foto de todos os contatos que tem uma. */
    fun remover(c: Context, aoMudar: (String) -> Unit = {}): String {
        val resolver = c.contentResolver
        var removidos = 0; var falhas = 0
        val cursor = resolver.query(ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID),
            ContactsContract.Data.MIMETYPE + "=?", arrayOf(CommonDataKinds.Photo.CONTENT_ITEM_TYPE), null)
        val ids = ArrayList<Long>()
        cursor?.use { cr -> while (cr.moveToNext() && ids.size < LIMITE_CONTATOS) ids.add(cr.getLong(0)) }
        for ((indice, id) in ids.withIndex()) {
            if (indice % 5 == 0) aoMudar("removendo|${indice + 1}/${ids.size}|Foto ${indice + 1}|processando")
            val ok = runCatching {
                resolver.delete(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, id), null, null) > 0
            }.getOrDefault(false)
            if (ok) removidos++ else falhas++
            aoMudar("contato|${indice + 1}/${ids.size}|Foto ${indice + 1}|${if (ok) "ok" else "falhou"}")
        }
        return JSONObject().put("status", "success").put("removidos", removidos).put("falhas", falhas).toString()
    }

    /**
     * Guarda a foto em Download/avatar-<numero>.jpg, como a opcao save_to_download da 031.
     * Devolve o caminho gravado ou vazio quando nao foi possivel.
     */
    fun salvarEmDownload(c: Context, numero: String, bytes: ByteArray): String {
        val nome = "avatar-" + numero.replace(Regex("[^0-9]"), "") + ".jpg"
        return runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                val valores = ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, nome)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                        android.os.Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = c.contentResolver.insert(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores) ?: return ""
                c.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                uri.toString()
            } else {
                val pasta = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS)
                if (!pasta.isDirectory && !pasta.mkdirs()) return ""
                val arquivo = java.io.File(pasta, nome)
                arquivo.writeBytes(bytes)
                arquivo.absolutePath
            }
        }.getOrDefault("")
    }

    /** Baixa a foto e grava em Downloads; vazio quando o download falha. */
    fun salvarUrlEmDownload(c: Context, numero: String, url: String): String {
        val bytes = baixarImagem(url) ?: return ""
        return salvarEmDownload(c, numero, bytes)
    }

    /** 031-obterAvatar: URL da foto de um numero (vazio quando nao existe). */
    fun obterAvatar(c: Context, dispositivo: String, numero: String, salvar: Boolean = false): String {
        val url = urlDoAvatar(c, dispositivo, numero)
        val saida = JSONObject().put("url", url).put("numero", numero)
        if (salvar && url.isNotBlank()) saida.put("arquivo", salvarUrlEmDownload(c, numero, url))
        return saida.toString()
    }
}
