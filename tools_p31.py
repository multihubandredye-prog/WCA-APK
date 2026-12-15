# -*- coding: utf-8 -*-
"""1.1.118 -- guia diz engrenagem, e o changelog conta os dois consertos (nos 5 catalogos)."""
import json
import pathlib

IDIOMAS = ('pt', 'en', 'fr', 'it', 'ru')
CAMINHO = pathlib.Path('android-wca/app/src/main/assets/idiomas')
passos = []

# --- 1) a frase da guia: relogio -> engrenagem (chave nova nos cinco catalogos) ---
VELHA = ('Cada linha da lista de perfis tem o ícone de relógio: são as propriedades daquele perfil, '
         'não do aplicativo. Fechar o cartão grava o que foi marcado.')
NOVA = ('Cada linha da lista de perfis tem o ícone de engrenagem: são as propriedades daquele perfil, '
        'não do aplicativo. Fechar o cartão grava o que foi marcado.')
VALOR = {
    'pt': NOVA,
    'en': ('Every row in the profiles list has the gear icon: those are that profile’s properties, not the '
           'app’s. Closing the card saves what was set.'),
    'fr': ('Chaque ligne de la liste des profils a l’icône engrenage : ce sont les propriétés de ce profil, '
           'pas de l’application. Fermer la fiche enregistre ce qui a été réglé.'),
    'it': ('Ogni riga dell’elenco dei profili ha l’icona dell’ingranaggio: sono le proprietà di quel profilo, '
           'non dell’app. Chiudere la scheda salva ciò che è stato impostato.'),
    'ru': ('В каждой строке списка профилей есть иконка шестерёнки: это свойства этого профиля, а не '
           'приложения. Закрытие карточки сохраняет выставленное.'),
}

GUIA = pathlib.Path('android-wca/app/src/main/assets/ajuda-wca.html')
g = GUIA.read_text(encoding='utf-8')
if NOVA in g:
    passos.append('guia (ja)')
else:
    assert g.count(VELHA) == 1, 'a frase da guia nao bate: %d' % g.count(VELHA)
    GUIA.write_text(g.replace(VELHA, NOVA), encoding='utf-8')
    passos.append('guia: engrenagem')

for i in IDIOMAS:
    p = CAMINHO / ('%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    dados.pop(VELHA, None)
    dados[NOVA] = VALOR[i]
    p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

# --- 2) as duas notas novas do changelog ---
NOTAS = {
    ('O ícone de propriedades na lista de perfis agora é uma engrenagem, e ela aparece desenhada: o SVG do '
     'botão só recebia o tamanho, sem fill:none nem stroke, então vinha preenchido de preto e parecia uma '
     'bolinha sem relação com propriedade nenhuma.'): {
        'en': ('The properties icon in the profiles list is now a gear, and it actually draws: the button’s SVG '
               'only got a size, with no fill:none or stroke, so it came in solid black and looked like a little '
               'ball with nothing to do with properties.'),
        'fr': ('L’icône de propriétés dans la liste des profils est maintenant un engrenage, et il s’affiche : '
               'le SVG du bouton ne recevait que la taille, sans fill:none ni stroke, il venait rempli de noir et '
               'ressemblait à une petite bille sans rapport avec les propriétés.'),
        'it': ('L’icona delle proprietà nell’elenco dei profili ora è un ingranaggio, e si vede: l’SVG del '
               'pulsante riceveva solo la dimensione, senza fill:none né stroke, quindi veniva riempito di nero e '
               'sembrava un pallino senza rapporto con le proprietà.'),
        'ru': ('Значок свойств в списке профилей теперь шестерёнка, и он действительно рисуется: SVG кнопки '
               'получал только размер, без fill:none и штриха, поэтому выходил залитым чёрным и выглядел как '
               'чёрный кружок, никак не связанный со свойствами.'),
    },
    ('O cartão de propriedades não fica mais atrás do teclado: a caixa de comentários deixou de herdar a altura '
     'alta das outras páginas, o cartão passou a se colar no topo e a rolar por dentro, e enquanto você digita '
     'ele limita a própria altura ao espaço que sobra acima do teclado.'): {
        'en': ('The properties card no longer sits behind the keyboard: the comment box stopped inheriting the '
               'tall height used elsewhere on the page, the card now sticks to the top and scrolls inside itself, '
               'and while you type it caps its own height to the space left above the keyboard.'),
        'fr': ('La fiche des propriétés ne reste plus derrière le clavier : la zone de commentaires n’hérite plus '
               'de la hauteur haute des autres pages, la fiche se colle en haut et défile à l’intérieur, et pendant '
               'que vous tapez elle limite sa propre hauteur à l’espace restant au-dessus du clavier.'),
        'it': ('La scheda delle proprietà non sta più dietro alla tastiera: la casella dei commenti non eredita più '
               'l’altezza alta delle altre pagine, la scheda si attacca in alto e scorre al suo interno, e mentre '
               'digiti limita la propria altezza allo spazio che resta sopra la tastiera.'),
        'ru': ('Карточка свойств больше не уходит за клавиатуру: поле комментария перестало наследовать большую '
               'высоту других страниц, карточка прижалась к верху и прокручивается внутри себя, а пока вы печатаете '
               'она ограничивает свою высоту тем местом, что остаётся над клавиатурой.'),
    },
}

CL = pathlib.Path('resources/changelog.txt')
texto = CL.read_text(encoding='utf-8')
novas = list(NOTAS)
if novas[0] in texto:
    passos.append('changelog (ja)')
else:
    linhas = texto.split('\n')
    assert linhas[0].strip() == '[16/12/2026]', linhas[0]
    assert all(n not in texto for n in novas)
    CL.write_text('\n'.join(linhas[:1] + ['➪ ' + n for n in novas] + linhas[1:]), encoding='utf-8')
    passos.append('changelog: 2 notas')

for i in IDIOMAS:
    p = CAMINHO / ('%s.json' % i)
    dados = json.loads(p.read_text(encoding='utf-8'))
    antes = len(dados)
    for nota in novas:
        dados[nota] = nota if i == 'pt' else NOTAS[nota][i]
    p.write_text(json.dumps(dados, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('%s: %d -> %d' % (i, antes, len(dados)))

print('%d passos: %s' % (len(passos), ', '.join(passos)))
