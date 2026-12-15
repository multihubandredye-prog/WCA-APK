# -*- coding: utf-8 -*-
"""1.1.115 -- ajuste das guardas que a mudanca do Flash mexeu."""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
EV = pathlib.Path('android-wca/tools/test_variaveis_evento.py')


def um(caminho, antigo, novo, nome):
    bruto = caminho.read_text(encoding='utf-8')
    if novo in bruto:
        print('  ja estava:', nome)
        return
    assert bruto.count(antigo) == 1, 'NO-FOUND[%s] (%d) %s' % (nome, bruto.count(antigo), antigo[:70])
    caminho.write_text(bruto.replace(antigo, novo, 1), encoding='utf-8')
    print('  ok:', nome)


# a janela e montada no arpao de teste, onde o perfil em edicao nao existe: as duas
# perguntas viram "nao" em vez de estourar -- mesmo cuidado de typeof window da aba avulsa.
um(ARQ,
   """function perfilTemAviso(){return gatilhosDoPerfil(atual).some(g=>g.tipo==='NOTIFICACAO')}
function perfilSoAviso(){const l=gatilhosDoPerfil(atual);return l.length>0&&l.every(g=>g.tipo==='NOTIFICACAO')}""",
   """function perfilTemAviso(){return typeof atual!=='undefined'&&gatilhosDoPerfil(atual).some(g=>g.tipo==='NOTIFICACAO')}
function perfilSoAviso(){const l=typeof atual==='undefined'?[]:gatilhosDoPerfil(atual);return l.length>0&&l.every(g=>g.tipo==='NOTIFICACAO')}""",
   'defesa do atual')

# as tres funcoes novas tem de ir para o arpao: a janela chama perfilTemAviso()
um(EV,
   """              'motivoDaVariavel', 'varPropriasLer', 'varPropriasGravar')""",
   """              'motivoDaVariavel', 'varPropriasLer', 'varPropriasGravar',
              # 16/12: a janela passou a olhar o perfil antes de montar grupo.
              'gatilhosDoPerfil', 'perfilTemAviso', 'perfilSoAviso')""",
   'PAINEL')

um(EV,
   """        self.assertEqual(21, len(pares), 'nomes amigaveis: %d' % len(pares))""",
   """        # 16/12: as dez variaveis do aviso entraram na janela (o grupo so aparece num
        # perfil com gatilho de notificacao, mas o rotulo tem de estar traduzido igual).
        self.assertEqual(31, len(pares), 'nomes amigaveis: %d' % len(pares))""",
   'conta nomes')

um(EV,
   """        self.assertEqual(9, len(grupos), 'secoes da janela: %d' % len(grupos))""",
   """        self.assertEqual(10, len(grupos), 'secoes da janela: %d' % len(grupos))""",
   'conta grupos')

um(EV,
   """        self.assertEqual(1, html.count('caixaVariaveis(box)'), 'mais de um painel por cartao duplica o botao')""",
   """        # 16/12: o cartao do Flash ganhou campo de texto livre, entao ha dois cartoes com
        # painel -- cada um com um so botao. Mais que isso e duplicacao dentro do cartao.
        self.assertEqual(2, html.count('caixaVariaveis(box)'), 'mais de um painel por cartao duplica o botao')""",
   'conta paineis')

um(EV,
   """        corpo = leitor[leitor.index('fun lerCom('):leitor.index('fun lerCom(') + 9000]""",
   """        inicio = leitor.index('fun lerComCache(')
        corpo = leitor[inicio:inicio + 9000]""",
   'lerComCache')
