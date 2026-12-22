import json
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / 'android-wca/app/src/main'

"""A janela PERFIS aberta vendo o motor ligar e desligar perfis na hora.

No aparelho (15/12): "ele desativa, só que não em tempo real com o aplicativo
aberto — tenho que entrar e sair do aplicativo para ver a funcionalidade
acontecendo". O motor gravava certo; era a tela, que guardava a foto do
documento tirada quando a janela abriu.

Estas travas cobrem o caminho inteiro, porque cada ponta sozinha parece inocente:
  * um único funnel de escrita (`salvar`) anunciando no fim;
  * a tela registrando e desregistrando o MESMO ouvinte (senão vaza e acorda
    janela fechada, que é exatamente o que `encerrada` existe para evitar);
  * a leitura indo no worker e nunca no fio da ponte;
  * o nome da função JS que a Kotlin chama sendo o mesmo que o HTML define;
  * o editor aberto acompanhando o estado dos outros perfis, para um salvar não
    desfazer em silêncio a mudança que o motor acabou de fazer.
"""


def rows(texto, busca):
    """As linhas de `texto` que contêm `busca`."""
    return [l for l in texto.splitlines() if busca in l]


class Anuncio(unittest.TestCase):
    def setUp(self):
        self.arm = (BASE / 'java/com/wca/independente/tarefas/ArmazenamentoFluxos.kt').read_text()
        self.tela = (BASE / 'java/com/wca/independente/tarefas/TelaTarefas.kt').read_text()
        self.html = (BASE / 'assets/tarefas-editor.html').read_text(encoding='utf-8')
        self.assertIn('function profileMudaram(json){', self.html)
        corpo = self.html.split('function profileMudaram(json){')[1]
        self.js = corpo[:corpo.index(chr(10) + '}')]

    def test_um_caminho_so_anuncia_depois_da_escrita(self):
        corpo = self.arm.split('fun save')[1].split('data class EstadoPerfis')[0]
        self.assertIn('a.finishWrite(out)', corpo)
        self.assertLess(corpo.index('a.finishWrite(out)'), corpo.index('anunciarMudanca()'),
                        'anuncia antes de o arquivo estar gravado')
        self.assertLess(corpo.index('catch (e: Exception)'), corpo.index('anunciarMudanca()'),
                        'anuncia antes do catch: uma escrita que falhou nao refaz a tela')
        # trocarAtivos grava pelo mesmo caminho: nao pode haver um segundo anuncio la'
        self.assertNotIn('anunciarMudanca()', self.arm.split('fun trocarAtivos')[1])

    def test_ovintes_sao_seguros_para_varios_fios_e_nunca_quebram_a_gravacao(self):
        self.assertIn('java.util.concurrent.CopyOnWriteArrayList', self.arm)
        anuncio = [l for l in self.arm.splitlines() if 'fun anunciarMudanca' in l][0]
        self.assertIn('runCatching', anuncio, 'um ouvinte quebrando nao pode derrubar o salvar')
        self.assertIn('fun aoMudar(ouvinte: () -> Unit)', self.arm)
        self.assertIn('fun deixarDeOuvir(ouvinte: () -> Unit)', self.arm)

    def test_tela_registra_e_desregistra_o_mesmo_ovinte(self):
        nome = re.search(r'private val (\w+): \(\) -> Unit', self.tela)
        self.assertTrue(nome, 'a tela nao guardou o ouvinte num val (desregistrar nao funciona)')
        self.assertIn('ArmazenamentoFluxos.aoMudar(%s)' % nome.group(1), self.tela)
        encerrar = [l for l in self.tela.splitlines() if l.strip().startswith('fun encerrar')][0]
        self.assertIn('ArmazenamentoFluxos.deixarDeOuvir(%s)' % nome.group(1), encerrar,
                      'a tela fecha e continua no registro')
        self.assertIn('main.removeCallbacks(puxarPerfis)', encerrar)

    def test_a_leitura_nao_e_no_fio_da_ponte_e_e_coalescida(self):
        bloco = self.tela.split('private val puxarPerfis')[1].split('private val ouvirPerfis')[0]
        self.assertIn('worker.execute', bloco, 'le o arquivo no fio que anunciou')
        self.assertIn('ArmazenamentoFluxos.listar', bloco)
        self.assertIn('if (encerrada || activity.isFinishing || activity.isDestroyed) return@Runnable', bloco,
                      'renova depois de a janela ter fechado')
        ouvir = [l for l in self.tela.splitlines() if 'private val ouvirPerfis' in l][0]
        self.assertIn('main.removeCallbacks(puxarPerfis)', ouvir, 'cada perfil do evento refaz a tela uma vez')
        self.assertIn('postDelayed(puxarPerfis, 160L)', ouvir)

    def test_a_ponte_e_a_pagina_tem_o_mesmo_nome_de_funcao(self):
        chamada = re.search(r'js\("(\w+)\(\$\{JSONObject\.quote\(bruto\)\}\)"\)', self.tela)
        self.assertTrue(chamada, 'a tela nao chama a funcao de renovacao')
        nome = chamada.group(1)
        self.assertEqual(nome, 'profileMudaram')
        self.assertIn('function %s(json){' % nome, self.html, 'o HTML nao define %s' % nome)
        avulso = (BASE / 'assets/tarefas-avulsas.html').read_text(encoding='utf-8')
        self.assertIn('function %s(json){' % nome, avulso, 'o arquivo gerado da aba ENVIOS ficou de fora')

    def test_a_pagina_nao_se_refaz_por_um_interruptor(self):
        self.assertIn('x=>x.dataset.perfil===f.id', self.js,
                      'procura a linha por indice: um perfil removido desloca todas')
        self.assertIn("const row=el('div',undefined,'profile-row'),info=el('div',undefined,'profile-info');row.dataset.perfil=f.id;",
                      self.html, 'a linha da lista nao guarda o id do perfil')
        guarda = [l for l in self.js.splitlines() if 'if(currentFlow||' in l][0]
        for nome in ('seletor', 'taskSelector', 'catalogo', 'gallery', 'gravando', 'alternando'):
            self.assertIn(nome, guarda, 'a renovacao pisa em %s' % nome)
        # o editor aberto so' acompanha o estado dos perfis que ele nao esta gravando
        self.assertIn('if(g.id===currentFlow.id)return', self.js)
        self.assertIn('render();window.scrollTo(0,y)', self.js, 'refazendo a estrutura nao devolve a rolagem')
        self.assertIn("@keyframes liveProfile", self.html, 'o aviso visual da linha que mudou nao existe')

    def test_nada_de_frase_nova_sem_traducao(self):
        pt = json.loads((BASE / 'assets/idiomas/pt.json').read_text(encoding='utf-8'))
        for frase in ('Ativo', 'Desativado', 'Perfil antigo: indisponível nesta prévia'):
            self.assertIn(frase, pt)
        for frase in set(re.findall(r"tr\('([^']*)'\)", self.js)):
            self.assertIn(frase, pt, 'frase da renovacao sem chave: %s' % frase)


if __name__ == '__main__':
    unittest.main()
