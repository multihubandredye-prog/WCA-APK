package com.wca.independente.receiver

import android.content.Context
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28])
class HistoricoOriginalTest {
    private lateinit var c: Context
    // 11/12, 10:54: com a fita, o HistoricoReceiver lembra do indice em memoria uma vez por
    // execucao. Apagar os arquivos por baixo dele (e' o que o @Before fazia) deixava a
    // memoria contando avisos que ja' nao existiam no disco -- no aplicativo isso nao
    // acontece, porque quem apaga a pasta e' o proprio sistema, junto com o processo.
    @Before fun limpar() { c=RuntimeEnvironment.getApplication(); runCatching { HistoricoReceiver.limpar(c) }; c.filesDir.resolve("receiver").deleteRecursively() }
    @Test fun originalExatoPrivadoComMiniaturaNaoAlteradaEEhApagadoComHistorico() {
        val raw="{  \"body\": {\"Payload\":{\"Type\":\"Unknown\",\"JpegThumbnail\":\"secret\"}}}\n"
        val evento=RegistroEvento.preparar(raw);HistoricoReceiver.adicionar(c,evento,raw.toByteArray(Charsets.UTF_8))
        val id=HistoricoReceiver.listar(c).getJSONObject(0).getString("original_id")
        assertEquals(raw,HistoricoReceiver.lerOriginal(c,id))
        assertEquals("[miniatura omitida]",HistoricoReceiver.listar(c).getJSONObject(0).getJSONObject("dados").getJSONObject("body").getJSONObject("Payload").getString("JpegThumbnail"))
        assertNull(HistoricoReceiver.lerOriginal(c,"../historico.json"));HistoricoReceiver.limpar(c);assertNull(HistoricoReceiver.lerOriginal(c,id));assertEquals(0,c.filesDir.resolve("receiver/originais").listFiles()?.size ?: 0)
    }
    /**
     * O teto de 50 era desta prova. Desde a 1.1.85 sao 5.000 avisos (e, desde a 1.1.86,
     * chegar neles RECOMEÇA a fita) -- e como o CI nunca rodou este arquivo, ele ficou
     * verde mentindo. Reancorado no que vale agora.
     */
    @Test fun originaisAcompanhamLimiteDeHistoricoERegistroAntigoNaoEhInventado() {
        val antigo=JSONObject().put("dados",JSONObject());HistoricoReceiver.adicionar(c,antigo)
        assertFalse(HistoricoReceiver.listar(c).getJSONObject(0).has("original_id"))
        for(i in 0..50) { val raw="{\"n\":$i}";HistoricoReceiver.adicionar(c,JSONObject().put("dados",JSONObject(raw)),raw.toByteArray()) }
        val arr=HistoricoReceiver.listar(c)
        // nenhum aviso caiu: 51 entraram, 51 estao la', cada um com o seu original
        assertEquals(51,arr.length())
        assertEquals(51,c.filesDir.resolve("receiver/originais").listFiles()?.size ?: 0)
        assertEquals("{\"n\":0}",HistoricoReceiver.lerOriginal(c,arr.getJSONObject(0).getString("original_id")))
        // a pagina pedida vem na ordem antigo -> nova, e sao os mais novos
        val pagina=HistoricoReceiver.listarUltimos(c,10)
        assertEquals(10,pagina.length())
        assertEquals(41,pagina.getJSONObject(0).getJSONObject("dados").optInt("n"))
        assertEquals(50,pagina.getJSONObject(9).getJSONObject("dados").optInt("n"))
        // o numero que fecha o ciclo e' o pedido do usuario
        assertEquals(5_000,HistoricoReceiver.MAX_EVENTOS)
    }
    @Test fun diagnosticoEhVinculadoSomenteAoEventoCorrespondente() {
        val id="a".repeat(32);val evento=JSONObject().put("dados",JSONObject()).put("diagnostico_id",id).put("diagnostico","PENDENTE")
        HistoricoReceiver.adicionar(c,evento);HistoricoReceiver.diagnostico(c,id,"CONVERSA_BLOQUEADA")
        assertEquals("CONVERSA_BLOQUEADA",HistoricoReceiver.listar(c).getJSONObject(0).getString("diagnostico"))
        HistoricoReceiver.diagnostico(c,"b".repeat(32),"DUPLICADO");assertEquals("CONVERSA_BLOQUEADA",HistoricoReceiver.listar(c).getJSONObject(0).getString("diagnostico"))
        HistoricoReceiver.limpar(c);HistoricoReceiver.diagnostico(c,id,"ENVIO_CONFIRMADO");assertEquals(0,HistoricoReceiver.listar(c).length())
    }
}
