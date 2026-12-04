"""Pedido dev151: a tela de contatos/grupos precisa animar ao abrir E ao fechar.

O seletor nao e overlay: abrirSeletorDestinos() troca o #app inteiro (renderSeletor).
Por isso a animacao tem dois lados:
  - entrada: keyframe no proprio .picker-card (CSS);
  - saida: classe `.saindo` posta antes de fechar, e o redesenho espera o keyframe
    terminar (animationend, com um limite de tempo para nunca travar a tela).

Sem SDK neste ambiente, os testes leem o CSS/JS gerados.
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parent.parent
CSS = (RAIZ / "tools/assets/avulso.css").read_text(encoding="utf-8")
SELETOR_JS = (RAIZ / "tools/assets/avulso-seletor.js").read_text(encoding="utf-8")
EXTRA = (RAIZ / "tools/assets/avulso-extra.js").read_text(encoding="utf-8")
AVULSAS = (RAIZ / "app/src/main/assets/tarefas-avulsas.html").read_text(encoding="utf-8")


class Entrada(unittest.TestCase):
    def test_picker_card_tem_keyframe_de_entrada(self):
        self.assertIn("body.aba-avulsa .picker-card{animation:perfil-borda 6s linear infinite,wca-seletor-entrada .26s ease-out}", CSS)

    def test_keyframe_de_entrada_existe_e_e_suave(self):
        trecho = CSS[CSS.index("@keyframes wca-seletor-entrada"):]
        trecho = trecho[:200]
        self.assertIn("opacity:0", trecho)
        self.assertIn("translateY(", trecho)
        self.assertIn("opacity:1", trecho)

    def test_entrada_reaproveita_a_linguagem_dos_cartoes(self):
        # mesmo movimento dos cartoes da aba (translateY + escala), nao um efeito novo
        editor = (RAIZ / "app/src/main/assets/tarefas-editor.html").read_text(encoding="utf-8")
        base = editor[editor.index("@keyframes wca-cartao-entrada"):]
        base = base[:220]
        self.assertIn("translateY", base)
        self.assertIn("scale", base)
        self.assertIn("scale", CSS[CSS.index("@keyframes wca-seletor-entrada"):][:200])


class Saida(unittest.TestCase):
    def test_classe_saindo_tem_keyframe_proprio(self):
        self.assertIn("body.aba-avulsa .picker-card.saindo{animation:perfil-borda 6s linear infinite,wca-seletor-saida .22s ease-in both}", CSS)
        trecho = CSS[CSS.index("@keyframes wca-seletor-saida"):]
        trecho = trecho[:200]
        self.assertIn("opacity:1", trecho)
        self.assertIn("opacity:0", trecho)

    def test_fechar_seletor_anima_antes_de_redesenhar(self):
        trecho = SELETOR_JS[SELETOR_JS.index("function fecharSeletor"):]
        trecho = trecho[:1600]
        self.assertIn("classList.add('saindo')", trecho)
        self.assertIn("animationend", trecho)
        self.assertIn("wca-seletor-saida", trecho)
        # limite de tempo: se o keyframe nao disparar, a tela fecha mesmo assim
        self.assertIn("setTimeout(bem,320)", trecho)

    def test_saida_respeita_sem_animacao(self):
        trecho = SELETOR_JS[SELETOR_JS.index("function fecharSeletor"):]
        # Janela ate o proximo `function` (a de 1200 chars parava antes do `seguir`
        # depois que o ramo da aba avulsa entrou na funcao).
        trecho = trecho[:trecho.index("function renderSeletor")]
        self.assertIn("sem-animacao", trecho)
        self.assertIn("if(!esperar){seguir();return}", trecho)
        # getAnimations evita esperar um animationend que o jsdom (e telas sem
        # animacao) nunca dispararia
        self.assertIn("typeof cartao.getAnimations==='function'", trecho)

    def test_css_desliga_as_duas_animacoes_em_sem_animacao(self):
        self.assertIn("body.sem-animacao .picker-card{animation:none!important}", CSS)
        self.assertIn("body.sem-animacao .picker-card.saindo{animation:none!important}", CSS)


class VoltarDuranteASaida(unittest.TestCase):
    def test_voltar_nao_fecha_o_app_no_meio_da_animacao(self):
        trecho = EXTRA[EXTRA.index("window.avulsoTemCamada"):]
        trecho = trecho[:900]
        self.assertIn("document.querySelector('.picker-card')return true", trecho.replace("if(document.querySelector('.picker-card'))return true","document.querySelector('.picker-card')return true"))


class ArquivoGerado(unittest.TestCase):
    def test_aba_gerada_tem_as_duas_animacoes(self):
        self.assertIn("wca-seletor-entrada", AVULSAS)
        self.assertIn("wca-seletor-saida", AVULSAS)
        self.assertIn(".picker-card.saindo", AVULSAS)


if __name__ == "__main__":
    unittest.main()
