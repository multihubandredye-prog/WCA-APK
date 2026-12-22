package com.wca.independente.tarefas

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import java.util.concurrent.Executor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Coordenadas do aparelho, pedidas apenas quando a tarefa escolhe "obter a localização atual".
 * Nunca guarda histórico nem envia nada; só devolve o último ponto conhecido ou uma leitura
 * curta. Falhas são explícitas para que o envio não saia com coordenadas inventadas.
 */
object LocalizacaoDispositivo {
    const val PERMISSAO_FINA = Manifest.permission.ACCESS_FINE_LOCATION
    const val PERMISSAO_GROSSA = Manifest.permission.ACCESS_COARSE_LOCATION
    private const val ESPERA_MS = 20_000L

    fun permitida(c: Context): Boolean {
        val fina = c.checkSelfPermission(PERMISSAO_FINA) == PackageManager.PERMISSION_GRANTED
        val grossa = c.checkSelfPermission(PERMISSAO_GROSSA) == PackageManager.PERMISSION_GRANTED
        return fina || grossa
    }

    /** Mensagem pronta para o aviso da tela; vazia quando está tudo certo. */
    fun warning(c: Context): String = when {
        !permitida(c) -> "Ative a permissão de localização para o WCA."
        !ligada(c) -> "Ative a localização do aparelho."
        else -> ""
    }

    @Volatile private var cacheUsada: Pair<Long, Boolean>? = null

    /** O aviso na tela inicial só faz sentido quando algum perfil pede a localização atual. */
    fun usadaEmAlgumPerfil(c: Context): Boolean = runCatching {
        val file = java.io.File(java.io.File(c.filesDir, "tarefas"), "fluxos.json")
        // Reaproveita a resposta enquanto o arquivo não mudar: isto roda a cada onResume.
        val marca = if (file.isFile) file.lastModified() else -1L
        val anterior = cacheUsada
        if (anterior != null && anterior.first == marca) anterior.second
        else {
            val text = ArmazenamentoFluxos.listar(c)
            val achou = temLocalizacaoAtual(org.json.JSONObject(text))
            cacheUsada = marca to achou
            achou
        }
    }.getOrDefault(false)

    private fun temLocalizacaoAtual(root: org.json.JSONObject): Boolean {
        val fluxos = root.optJSONArray("fluxos") ?: return false
        for (i in 0 until fluxos.length()) {
            val etapas = fluxos.optJSONObject(i)?.optJSONArray("etapas") ?: continue
            for (j in 0 until etapas.length()) {
                val actions = etapas.optJSONObject(j)?.optJSONArray("actions") ?: continue
                for (k in 0 until actions.length()) {
                    val action = actions.optJSONObject(k) ?: continue
                    if (action.optString("type") == "LOCALIZACAO" &&
                        action.optJSONObject("localizacao")?.optBoolean("current", false) == true) return true
                }
            }
        }
        return false
    }

    fun ligada(c: Context): Boolean = runCatching {
        val manager = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (Build.VERSION.SDK_INT >= 28) manager.isLocationEnabled
        else manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }.getOrDefault(false)

    /** Lê a posição dentro do processo de envio; nunca roda na thread principal. */
    fun obter(c: Context): Pair<String, String> {
        check(permitida(c)) { "Ative a permissão de localização para o WCA." }
        val manager = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        check(ligada(c)) { "Ative a localização do aparelho." }
        val provedores = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        check(provedores.isNotEmpty()) { "Nenhuma fonte de localização está ativa no aparelho." }
        // Um ponto recente (até 5 minutos) evita esperar o GPS com o usuário parado.
        val conhecido = provedores.mapNotNull { p ->
            runCatching { manager.getLastKnownLocation(p) }.getOrNull()
        }.filter { System.currentTimeMillis() - it.time <= 5 * 60_000L }.maxByOrNull { it.time }
        val ponto = conhecido ?: obterAgora(manager, provedores.first())
            ?: error("Não foi possível obter a localização agora. Tente novamente em alguns segundos.")
        return MotorFluxo.TarefaLocalizacao.formatar(ponto.latitude) to
            MotorFluxo.TarefaLocalizacao.formatar(ponto.longitude)
    }

    private fun obterAgora(manager: LocationManager, provedor: String): android.location.Location? {
        val sinal = CancellationSignal()
        val pronto = CountDownLatch(1)
        // Executor direto: o callback só libera a espera; a thread de envio continua sendo a nossa.
        val direto = Executor { it.run() }
        var ponto: android.location.Location? = null
        return try {
            manager.getCurrentLocation(provedor, sinal, direto) { l ->
                ponto = l
                pronto.countDown()
            }
            pronto.await(ESPERA_MS, TimeUnit.MILLISECONDS)
            ponto
        } finally {
            sinal.cancel()
        }
    }
}
