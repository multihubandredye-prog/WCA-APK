# -*- coding: utf-8 -*-
"""1.1.189 — pedido de 20/12 (noite):

(a) o bonequinho arrastado tem que FIXAR onde o usuario solta (a atualizacao
    da tela o puxava de volta para a linha) e subir um pouquinho para a linha
    nao cortar as pernas;
(b) biblioteca de audios na caixa postal: o campo de audio vira um seletor
    (sem digitar), todo audio escolhido fica guardado para troca rapida e da'
    para excluir os adicionados (o padrao nunca).
"""
import pathlib
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
JAVA = RAIZ / 'android-wca/app/src/main/java/com/wca/independente'
ASSETS = RAIZ / 'android-wca/app/src/main/assets'


class RoboFixadoOndeOUsuarioSolta(unittest.TestCase):
    def test_o_atualizar_da_tela_nao_puxa_o_robo_de_volta(self):
        main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.assertIn('if (ok && tem && roboEmCasa) roboNaLinha()', main,
                      "so recompoe a posicao quando ele esta em casa")
        self.assertIn('roboEmCasa = false', main, 'arrastar tira ele de casa')

    def test_a_casa_e_o_cantinho_do_cabecalho(self):
        # 21/12: a casa do robo voltou a ser o cantinho do cabecalho (a linha
        # nao e' mais a casa — "voltar ao que tava antes").
        main = (JAVA / 'MainActivity.kt').read_text(encoding='utf-8')
        self.assertIn('(header.height - alturaRobo) / 2', main,
                      'o robo fica centralizado no cabecalho')


class BibliotecaDeAudios(unittest.TestCase):
    def setUp(self):
        self.kt = (JAVA / 'CaixaPostal.kt').read_text(encoding='utf-8')
        self.html = (ASSETS / 'caixa-postal.html').read_text(encoding='utf-8')
        self.guia = (ASSETS / 'ajuda-wca.html').read_text(encoding='utf-8')

    def test_o_escolhido_fica_guardado_na_biblioteca(self):
        self.assertIn('"audio-call/biblioteca"', self.kt)
        self.assertIn('listaAudiosJson', self.kt)
        self.assertIn('.writeText(nome)', self.kt, 'o nome real fica ao lado do arquivo')
        self.assertIn('fun excluirAudio(caminho: String)', self.kt)
        self.assertIn('Só áudios da lista podem ser excluídos.', self.kt)

    def test_o_campo_de_audio_vira_seletor(self):
        self.assertIn("$('audio').readOnly=true", self.html, 'nao digita no campo')
        self.assertIn("$('audio').onclick=()=>abrirListaAudios()", self.html)
        self.assertIn('id="audioOverlay"', self.html)
        self.assertIn('id="delOverlay"', self.html)
        self.assertIn('function abrirListaAudios(pede)', self.html)  # pede=false = so re-renderiza (21/12)
        self.assertIn('function atualizarAudios(l)', self.html)
        self.assertIn('Postal.excluirAudio(x.caminho)', self.html)
        # 20/12 (tarde): a lista abre como um SELECT pequeno -- tocar no audio ja
        # escolhe e fecha; nada de CONCLUIR nem de janela de tela inteira.
        self.assertIn('#audioOverlay .selected{height:auto;width:min(46rem,100%)', self.html, 'janela pequena, tipo select')
        self.assertIn("definirAudio(x.caminho,x.nome);$('audioOverlay').hidden=true", self.html, 'toque escolhe e fecha')
        self.assertNotIn('id="audioDone"', self.html, 'sem CONCLUIR')
        # 21/12: o campo e' um seletor de verdade — sem placeholder de caminho,
        # sem "informe o caminho", com seta de lista.
        self.assertIn('id="audio" readonly placeholder="—"', self.html)
        self.assertNotIn('Informe o caminho completo', self.html)
        self.assertIn('#audio{cursor:pointer', self.html)

    def test_o_audio_em_uso_sempre_aparece_na_lista(self):
        # Pedido de 21/12: "nao consigo selecionar o audio ja existente" — o audio
        # em uso entra na lista mesmo fora da biblioteca, e o padrao baixa sozinho.
        self.assertIn("listaAudios.push({nome:audioNome||nomeDe(audioPath),caminho:audioPath,padrao:false,fixa:true})", self.html)
        self.assertIn('if (padrao == null) naFila {', self.kt)
        self.assertIn('MidiasWca.baixarTudo(activity.applicationContext)', self.kt)

    def test_a_lista_vem_no_estado_e_troca_por_toque(self):
        self.assertIn('Array.isArray(x.audios)', self.html)
        self.assertIn('.put("audios",lista)', self.kt)
        self.assertIn('definirAudio(x.caminho,x.nome)', self.html, 'toque no nome troca o audio')
        self.assertIn("trUi('Padrão')", self.html, 'o padrao vem marcado')

    def test_o_padrao_nao_e_excluido_e_o_guia_explica(self):
        # 21/12: o x fica so nos adicionados da biblioteca; o padrao e o audio em
        # uso fora dela entram fixos (sem x).
        self.assertIn('if(!x.padrao&&!x.fixa)', self.html, 'o x so aparece nos adicionados')
        self.assertIn('o áudio padrão não pode ser excluído', self.guia)
        self.assertIn('<td>Lista de áudios</td>', self.guia)


if __name__ == '__main__':
    unittest.main()
