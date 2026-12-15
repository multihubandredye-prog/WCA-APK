# -*- coding: utf-8 -*-
"""1.1.117 -- conferir_apk.py cobra no artefato o que mudou no 16/12 a tarde.

As checas usam as mesmas ancoras do portao, mas lidas do APK empacotado: dex, assets e catalogos.
Toda string foi conferida no arquivo de origem antes de entrar aqui.
"""
import pathlib

P = pathlib.Path('android-wca/tools/conferir_apk.py')
s = P.read_text(encoding='utf-8')

# 1) a pagina de ajuda entra na lista de assets lidos
antigo_ler = """        if nome.endswith('tarefas-editor.html'):
            editor = z.read(nome).decode('utf-8')
        else:
            avulsas = z.read(nome).decode('utf-8')
"""
novo_ler = antigo_ler + """    ajuda = z.read('assets/ajuda-wca.html').decode('utf-8') if 'assets/ajuda-wca.html' in nomes else ''
    confere('a guia de ajuda esta empacotada', bool(ajuda) and '</html>' in ajuda)
"""
assert s.count(antigo_ler) == 1, 'leitura dos assets'
s = s.replace(antigo_ler, novo_ler)

# 2) checas do tempo de espera, das propriedades na lista, da marcacao e do resumo do grupo
antigo = """    confere('o flash de segundos em branco salva', "a.tipo!=='FLASH'" in editor)
    for i in IDIOMAS:
        confere('%s com o rotulo do gatilho de notificacao' % i, 'Notificação de aplicativo' in catalogo[i])
        confere('%s com a nota do acesso as notificacoes' % i,
                'Onde procurar' in catalogo[i] and 'Só notificações novas' in catalogo[i])
"""
novo = '''    confere('o flash de segundos em branco salva', "a.tipo!=='FLASH'" in editor)
    # 16/12, quarta cobranca no aparelho: tempo de espera e nota por perfil, propriedades na
    # lista (nao dentro de EDITAR PERFIL) e a marcacao por toque longo que nao pegava.
    confere('o perfil guarda o tempo de espera', tem(dex, 'atrasoSegundos')
            and 'atrasoSegundos' in editor and 'atrasoSegundos' in avulsas)
    confere('a espera agenda sem segurar a fila do motor', tem(dex, 'processarAgendado')
            and tem(dex, 'ADIADO'))
    confere('o perfil guarda a nota', tem(dex, 'comentario')
            and "tr('Comentários')" in editor and "tr('Comentários')" in avulsas)
    confere('a nota e o tempo passam pelo validador',
            tem(dex, 'A nota do perfil passa de 500 caracteres.')
            and 'Math.min(3600,' in editor and ".slice(0,500)" in editor
            and "campoSegundos.max='3600'" in editor)
    confere('o tempo marcado volta na lista', 'tempoDeEsperaLegivel' in editor
            and 'tempoDeEsperaLegivel' in avulsas and "tr('min')" in editor and "tr('h')" in editor)
    confere('as propriedades moram na lista de perfis',
            "tr('Propriedades do perfil')" in editor and 'prop-icone' in editor
            and 'prop-icone' in avulsas and 'Propriedades do perfil' in catalogo['pt'])
    confere('o botao propriedades saiu de dentro do editar perfil',
            "tr('PROPRIEDADES DO PERFIL'), abrirPropriedades" not in editor)
    confere('fechar o cartao das propriedades grava a passada',
            'fecharJanela(fundo);gravar()' in editor and 'fecharJanela(fundo);gravar()' in avulsas)
    barra = editor.split('function barraSelecao(){', 1)[1].split('\\nfunction ')[0]
    confere('a barra da marcacao tem as tres acoes em lote',
            "button(tr('ATIVAR')" in barra and "button(tr('DESATIVAR')" in barra
            and "button(tr('EXCLUIR'),()=>excluirSelecionados()" in barra
            and 'function excluirSelecionados' in editor and 'function marcarTodos' in editor)
    confere('a barra da marcacao nao tem botao SAIR', "tr('SAIR')" not in editor
            and 'const cabProp=' not in editor)
    confere('o toque longo marca a linha', 'setTimeout(reconhecer,420)' in editor
            and "row.addEventListener('touchstart',esperar,{passive:true})" in editor
            and "row.addEventListener('touchmove',mover,{passive:true})" in editor
            and "row.addEventListener('contextmenu',ev=>{ev.preventDefault()" in editor
            and '>12' in editor and 'setTimeout(reconhecer,420)' in avulsas)
    confere('a linha nao seleciona texto nem chama o menu do android',
            '.profile-row,.profile-row *{-webkit-user-select:none' in editor
            and '-webkit-touch-callout:none' in editor)
    confere('o voltar do Android desfaz a marcacao antes de fechar',
            tem(dex, 'tratarVoltarEmJanelas')
            and 'voltarEditor(){if(selecionados){sairSelecao();return true}' in editor
            and 'voltarEditor(){if(selecionados){sairSelecao();return true}' in avulsas)
    # 16/12: o resumo do grupo ("7 novas mensagens") acionava o perfil uma segunda vez por aviso.
    confere('o ouvinte ve o resumo do grupo', tem(dex, 'isGroup') and tem(dex, 'notif_grupo')
            and 'notif_grupo' in editor and 'notif_grupo' in avulsas)
    confere('o motor conhece a chave do resumo', tem(dex, 'notificacaoSemGrupo'))
    confere('a chave do resumo esta no cartao do gatilho',
            "tr('Ignorar o resumo do grupo')" in editor and 'notificacaoSemGrupo' in editor
            and 'Ignorar o resumo do grupo' in catalogo['pt'])
    confere('a trilha dos avisos diz qual era o caso',
            'app-trilho-marca' in editor and "tr('resumo')" in editor and "tr('reposta')" in editor)
    confere('a guia do apk cobre o que mudou', 'Marcar vários perfis de uma vez' in ajuda
            and 'Ajustes, Aplicativos, Acesso especial' in ajuda
            and 'Propriedades do perfil: tempo de espera e comentários' in ajuda
            and 'resumo (era a linha do grupo)' in ajuda and 'espera 45 s' in ajuda
            and ajuda.count('<details>') == ajuda.count('</details>'))
    for i in IDIOMAS:
        confere('%s com o rotulo do gatilho de notificacao' % i, 'Notificação de aplicativo' in catalogo[i])
        confere('%s com a nota do acesso as notificacoes' % i,
                'Onde procurar' in catalogo[i] and 'Só notificações novas' in catalogo[i])
        confere('%s com a espera, a nota e o relogio da lista' % i,
                'Tempo de espera (segundos)' in catalogo[i] and 'Comentários' in catalogo[i]
                and 'Propriedades do perfil' in catalogo[i]
                and 'Ignorar o resumo do grupo' in catalogo[i]
                and '0 = roda na hora' in catalogo[i]
                and 'resumo' in catalogo[i] and 'reposta' in catalogo[i])
    # cada frase da guia e uma chave do catalogo: o portao corta a guia em todo tag
    frases = [k for k in catalogo['pt'] if 'resumo do grupo' in k or 'botão voltar do Android' in k
              or k.startswith('Marcar vários perfis') or k.startswith('Propriedades do perfil:')]
    confere('as frases novas da guia passam de 7', len(frases) >= 7)
    for i in IDIOMAS:
        confere('%s com todas as frases novas da guia' % i, all(k in catalogo[i] for k in frases))
'''
assert s.count(antigo) == 1, 'bloco de notificacao'
s = s.replace(antigo, novo)

P.write_text(s, encoding='utf-8')
print('ok: conferir_apk.py com as checas do 1.1.117')
