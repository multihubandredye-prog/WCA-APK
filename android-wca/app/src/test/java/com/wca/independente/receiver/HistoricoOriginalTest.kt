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
    @Before fun limpar() { c=RuntimeEnvironment.getApplication();c.filesDir.resolve("receiver").deleteRecursively() }
    @Test fun originalExatoPrivadoComMiniaturaNaoAlteradaEEhApagadoComHistorico() {
        val raw="{  \"body\": {\"Payload\":{\"Type\":\"Unknown\",\"JpegThumbnail\":\"secret\"}}}\n"
        val evento=RegistroEvento.preparar(raw);HistoricoReceiver.adicionar(c,evento,raw.toByteArray(Charsets.UTF_8))
        val id=HistoricoReceiver.listar(c).getJSONObject(0).getString("original_id")
        assertEquals(raw,HistoricoReceiver.lerOriginal(c,id))
        assertEquals("[miniatura omitida]",HistoricoReceiver.listar(c).getJSONObject(0).getJSONObject("dados").getJSONObject("body").getJSONObject("Payload").getString("JpegThumbnail"))
        assertNull(HistoricoReceiver.lerOriginal(c,"../historico.json"));HistoricoReceiver.limpar(c);assertNull(HistoricoReceiver.lerOriginal(c,id));assertEquals(0,c.filesDir.resolve("receiver/originais").listFiles()?.size ?: 0)
    }
    @Test fun originaisAcompanhamLimiteDeHistoricoERegistroAntigoNaoEhInventado() {
        val antigo=JSONObject().put("dados",JSONObject());HistoricoReceiver.adicionar(c,antigo)
        assertFalse(HistoricoReceiver.listar(c).getJSONObject(0).has("original_id"))
        for(i in 0..50) { val raw="{\"n\":$i}";HistoricoReceiver.adicionar(c,JSONObject().put("dados",JSONObject(raw)),raw.toByteArray()) }
        val arr=HistoricoReceiver.listar(c);assertEquals(50,arr.length());assertEquals(50,c.filesDir.resolve("receiver/originais").listFiles()?.size)
        assertEquals("{\"n\":1}",HistoricoReceiver.lerOriginal(c,arr.getJSONObject(0).getString("original_id")))
    }
    @Test fun diagnosticoEhVinculadoSomenteAoEventoCorrespondente() {
        val id="a".repeat(32);val evento=JSONObject().put("dados",JSONObject()).put("diagnostico_id",id).put("diagnostico","PENDENTE")
        HistoricoReceiver.adicionar(c,evento);HistoricoReceiver.diagnostico(c,id,"CONVERSA_BLOQUEADA")
        assertEquals("CONVERSA_BLOQUEADA",HistoricoReceiver.listar(c).getJSONObject(0).getString("diagnostico"))
        HistoricoReceiver.diagnostico(c,"b".repeat(32),"DUPLICADO");assertEquals("CONVERSA_BLOQUEADA",HistoricoReceiver.listar(c).getJSONObject(0).getString("diagnostico"))
        HistoricoReceiver.limpar(c);HistoricoReceiver.diagnostico(c,id,"ENVIO_CONFIRMADO");assertEquals(0,HistoricoReceiver.listar(c).length())
    }
}
