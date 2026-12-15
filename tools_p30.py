# -*- coding: utf-8 -*-
"""1.1.118 -- o icone virou engrenagem (e ganha traco) e o cartao sobe para o teclado.

Prints do 16/12: "esse icone nao tem nada a ver com o icone de propriedades, pode ser uma
simples engrenagem" e "quando abre as propriedades o teclado fica por cima".

Causas achadas no arquivo:
  - `.profile-actions button.prop-icone svg` so' dava width/height; sem fill:none e
    stroke:currentColor o SVG vinha preenchido de preto -- um disco, nao um relogio;
  - `input(...,multi=true)` cria textarea e a pagina tem `textarea{min-height:29.16667rem}`:
    o cartao ficava alto demais e, ancorado no centro do overlay, metade ia para tras
    do teclado. O teclado-formularios.js ja' marca body.wca-digitando ao focar; faltava
    a regra que usa essa marca para colar o cartao no topo e deixa-lo rolar.
"""
import pathlib

P = pathlib.Path('android-wca/app/src/main/assets/tarefas-editor.html')
s = P.read_text(encoding='utf-8')
feitos = []


def trocar(rotulo, de, para, vezes=1):
    global s
    n = s.count(de)
    assert n == vezes, '%s: %d ancoras, esperava %d' % (rotulo, n, vezes)
    s = s.replace(de, para)
    feitos.append(rotulo)


ENGRANAGEM = ('<circle cx="12" cy="12" r="3"/><path d="M19.9 15.1a1.7 1.7 0 0 0 .3 1.9l.1.1a2 2 0 1 1-2.8 2.8'
              'l-.1-.1a1.7 1.7 0 0 0-1.9-.3 1.7 1.7 0 0 0-1 1.5v.2a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.6'
              'a1.7 1.7 0 0 0-1.9.4l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.9 1.7 1.7 0 0 0-1.5-1H2'
              'a2 2 0 1 1 0-4h.2a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.9l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1'
              'a1.7 1.7 0 0 0 1.9.3H9a1.7 1.7 0 0 0 1-1.5V2a2 2 0 1 1 4 0v.2a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.9-.3l.1-.1'
              'a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.9V9a1.7 1.7 0 0 0 1.5 1h.2a2 2 0 1 1 0 4h-.2'
              'a1.7 1.7 0 0 0-1.5 1z"/>')

# 1 -- a engrenagem entra no catalogo de caminhos, ao lado do relogio que ja' existia
trocar('caminho da engrenagem',
       "tela:'<path d=\"M4 9V4h5\"/><path d=\"M15 4h5v5\"/><path d=\"M20 15v5h-5\"/><path d=\"M9 20H4v-5\"/>'};function icone",
       "tela:'<path d=\"M4 9V4h5\"/><path d=\"M15 4h5v5\"/><path d=\"M20 15v5h-5\"/><path d=\"M9 20H4v-5\"/>',"
       "engrenagem:'" + ENGRANAGEM + "'};function icone")

# 2 -- a linha da lista usa a engrenagem; o relogio continua para os gatilhos de horario
trocar('icone da linha', "relogio.append(icone('relogio'));", "relogio.append(icone('engrenagem'));")

# 3 -- o svg do botao herda a cor do botao (sem isso ele vem preto e vira uma bolinha)
trocar('traco do icone',
       ".profile-actions button.prop-icone svg{width:1.7rem;height:1.7rem}",
       ".profile-actions button.prop-icone svg{width:2rem;height:2rem;fill:none;stroke:currentColor;"
       "stroke-width:1.9;stroke-linecap:round;stroke-linejoin:round}")

# 4 -- as regras do cartao: colar no topo, rolar por dentro, textarea curta, e subir quando o teclado abre
trocar('regras do cartao',
       ".profile-actions button.prop-icone span{font-size:1.2rem;color:#e8d38a}",
       ".profile-actions button.prop-icone span{font-size:1.2rem;color:#e8d38a}"
       ".select-overlay.prop-overlay{align-items:flex-start;overflow:auto;padding-top:6vh}"
       ".prop-nota{min-height:9rem;resize:vertical}"
       "body.wca-digitando .select-overlay.prop-overlay{padding-top:1rem}"
       "body.wca-digitando .select-overlay.prop-overlay .prop-cartao{max-height:46vh}")

# 5 -- o cartao das propriedades se marca com as classes que as regras acima usam
trocar('classes do overlay',
       "dialogo.setAttribute('aria-label',tr('Propriedades do perfil'));",
       "dialogo.setAttribute('aria-label',tr('Propriedades do perfil'));"
       "fundo.classList.add('prop-overlay');dialogo.classList.add('prop-cartao');")

# 6 -- tres linhas de nota ja' bastam; o resto e' rolagem. A classe e' propria
# (nao "textarea" qualificado) porque test_variaveis_evento mede a cascata dos min-height
# por seletor terminado em textarea: uma regra nova ali passaria a vencer a legenda de midia.
trocar('altura da nota',
       "campoComentario.placeholder=tr('Só para você: fica guardado no perfil.');",
       "campoComentario.placeholder=tr('Só para você: fica guardado no perfil.');"
       "campoComentario.classList.add('prop-nota');campoComentario.rows=3;")

P.write_text(s, encoding='utf-8')
print('%d passos: %s' % (len(feitos), ', '.join(feitos)))
