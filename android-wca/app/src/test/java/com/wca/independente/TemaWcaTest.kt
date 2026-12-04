package com.wca.independente

import android.content.Context
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28])
class TemaWcaTest {
    private lateinit var c:Context
    @Before fun inicializar() { c=RuntimeEnvironment.getApplication(); c.getSharedPreferences("configuracoes_aplicativo",Context.MODE_PRIVATE).edit().clear().commit() }
    @Test fun padraoNaoAlteraHtmlOuCor() {
        val html="<html><head><style>body{background:#030508;color:#fff}</style></head><body>#b5fb2a</body></html>"
        assertEquals("padrao",TemaWca.selecionado(c));assertEquals(html,TemaWca.aplicarHtml(c,html));assertEquals(Color.WHITE,TemaWca.adaptar(c,Color.WHITE,true))
    }
    @Test fun temasPersistemEAlteramApenasCss() {
        val html="<html><head><style>body{background:#030508;color:#e3f1ef}.primary{background:#b5fb2a;color:#102516}</style></head><body>#b5fb2a<script>const cor='#b5fb2a'</script></body></html>"
        for(id in listOf("eclipse","claro","oceano","floresta","poente")) {
            TemaWca.definir(c,id);assertEquals(id,TemaWca.selecionado(c));val resultado=TemaWca.aplicarHtml(c,html)
            assertNotEquals(html,resultado);assertTrue(resultado.contains("<body>#b5fb2a<script>const cor='#b5fb2a'</script></body>"))
            if(id=="claro") { assertTrue(resultado.contains("#f5f6fa"));assertTrue(resultado.contains("#4f46e5"));assertTrue(resultado.contains("#1b1f2a")) }
            if(id=="eclipse") assertTrue(resultado.contains("#000000"))
        }
    }
    @Test fun avisosVermelhosPreservados() {
        TemaWca.definir(c,"claro");val vermelho=Color.parseColor("#ff5555");assertEquals(vermelho,TemaWca.adaptar(c,vermelho,true))
    }
}
