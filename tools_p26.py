# -*- coding: utf-8 -*-
"""1.1.117 -- a guia de ajuda reescrita em texto corrido.

O portao (test_guia_ajuda.test_todo_texto_visivel_tem_traducao) cobra CADA fragmento de
texto visivel da guia nos 5 catalogos, e ele corta o texto em todo tag: paragrafo com
<b> no meio vira tres chaves. As notas novas ficam sem marca interna -- uma frase, uma
chave -- e o `>` e' escrito por extenso para o caminho dos Ajustes nao virar duas chaves.
"""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/ajuda-wca.html')
s = ARQ.read_text(encoding='utf-8')

NOTA = """<details><summary>Notificação de aplicativo<span class="tag">NOTIFICACAO</span><span class="seta">›</span></summary><div class="corpo">
<p>Dispara quando um aplicativo do aparelho posta uma notificação. Não passa pelo WhatsApp nem pela API: é o próprio Android entregando o aviso ao WCA.</p>
<p>Precisa do acesso em Ajustes, Aplicativos, Acesso especial, Aplicativos de notificação, ligado para o WCA. Sem isso o sistema não entrega nada e nenhum perfil desse tipo roda; a tela avisa dentro do cartão do gatilho. Depois de atualizar o APK o Android costuma parar de entregar: o WCA pede a reconexão sozinho ao abrir, e o cartão mostra se está conectado agora.</p>
<p>SELECIONAR APLICATIVO abre uma grade com o ícone de cada aplicativo instalado; não é para digitar nome nem pacote. O interruptor todos os aplicativos mostra também os que só postam aviso e nunca aparecem na launcher.</p>
<p>Onde procurar, Comparação e Texto: procure no título, no corpo ou nos dois. Texto vazio significa que qualquer notificação daquele aplicativo aciona o perfil.</p>
<p>Só notificações novas aciona uma vez por conteúdo. O Android re-posta o mesmo aviso a cada mudança (um chat que atualiza o resumo, um download que anda); desligado, o perfil também roda nesses re-postes. É filtro de conteúdo que mudou, não é filtro de mensagem de verdade.</p>
<p>Ignorar o resumo do grupo: o Android junta os avisos de um mesmo chat numa linha separada, do tipo Divulgação 02, 7 novas mensagens. Essa linha muda de texto a cada mensagem, então passa em Só notificações novas e acionava o perfil uma segunda vez por conversa. Ligado, o resumo fica de fora e só as mensagens acionam.</p>
<p>AVISOS RECEBIDOS PELO WCA lista os últimos cinco avisos que o celular entregou ao WCA, com o resultado de cada um. É o que responde o WCA recebeu e não fez nada.</p>
<p>Nas tarefas use {notif_app}, {notif_pacote}, {notif_titulo}, {notif_texto}, {notif_sub}, {notif_linhas}, {notif_categoria}, {notif_grupo}, {notif_hora}, {notif_data} e {notif_data_hora}. Na tarefa Flash de teste do perfil dá para escrever o título e o texto do cartão; com o texto vazio o cartão mostra a lista automática das variáveis.</p>
</div></details>
"""

LISTA = """<details><summary>Marcar vários perfis de uma vez<span class="seta">›</span></summary><div class="corpo">
<p>Com muitos perfis na lista, segure o dedo sobre um deles por cerca de meio segundo. A linha entra em marcação: os botões de EDITAR e EXCLUIR somem e aparece a barra com a contagem dos selecionados e as três ações ATIVAR, DESATIVAR e EXCLUIR.</p>
<p>Toque nos outros perfis para somar; toque de novo para tirar. Arrastar a lista com o dedo rola a tela e não marca nada.</p>
<p>EXCLUIR pede confirmação uma vez só para o lote, e as mensagens do WhatsApp não são afetadas. O salvar é um só para todos os perfis marcados.</p>
<p>Para sair da marcação use o botão voltar do Android: ele desfaz a marcação primeiro e só fecha a janela depois.</p>
<p>Perfis sem texto de tarefa não podem ser ligados; a barra avisa um por um, como faz o interruptor da linha.</p>
</div></details>
<details><summary>Propriedades do perfil: tempo de espera e comentários<span class="seta">›</span></summary><div class="corpo">
<p>Cada linha da lista de perfis tem o ícone de relógio: são as propriedades daquele perfil, não do aplicativo. Fechar o cartão grava o que foi marcado.</p>
<p>Tempo de espera (segundos): casou o gatilho, o WCA espera esse tempo antes de rodar as tarefas. Zero roda na hora. O máximo é uma hora. É o Tempo de espera do Tasker, mas por perfil.</p>
<p>A espera não vale para o horário agendado, ali a hora marcada já é o atraso. Ela também nunca segura as outras conversas: quem está esperando fica fora da fila do motor.</p>
<p>Num perfil de notificação, enquanto o perfil espera, a trilha do cartão mostra AGUARDANDO O TEMPO e depois é atualizada com o resultado.</p>
<p>Comentários é uma nota sua, guardada no perfil. Não muda nada no que o perfil faz, não é variável e não reinicia nada em andamento.</p>
<p>O tempo marcado aparece na lista, junto do nome: espera 45 s, espera 1.5 min, espera 2 h.</p>
</div></details>
"""

PROBLEMA = """<details><summary>NÃO CASOU COM NENHUM PERFIL na tela de recebimentos<span class="seta">›</span></summary><div class="corpo">
<p>Significa que o evento chegou ao WCA, mas nenhum perfil ativo aceitou aquele evento. Não é erro de rede nem mensagem perdida. No gatilho de notificação as causas mais comuns são estas:</p>
<p>O aviso é o resumo do grupo (a linha 7 novas mensagens que o Android junta), não uma mensagem. Ligando Ignorar o resumo do grupo no gatilho ela para de aparecer como aviso perdido.</p>
<p>É re-postagem do mesmo aviso com Só notificações novas ligado.</p>
<p>O perfil está desligado no interruptor da lista, o gatilho aponta para outro aplicativo, ou o texto procurado não está no campo escolhido.</p>
<p>O evento chegou fora da faixa de dias e horários do perfil.</p>
<p>Na trilha AVISOS RECEBIDOS PELO WCA cada linha traz uma marca pequena quando é o caso: resumo (era a linha do grupo) ou reposta (o mesmo conteúdo outra vez).</p>
<p>Os rótulos da trilha querem dizer: EXECUTOU; NADA EXECUTOU, que casou mas nenhuma tarefa rodou; NÃO CASOU COM NENHUM PERFIL; JÁ RODOU ANTES, quando o mesmo evento chegou duas vezes; AGUARDANDO O TEMPO, com o perfil no tempo de espera; WCA INDISPONÍVEL; WCA OCUPADO, com a fila cheia; e ERRO NO WCA.</p>
</div></details>
"""
feitos = []

# os blocos que eu tinha inserido com marca interna sobram; vao embora antes da versao limpa
for marcador, novo, nome in (('<details><summary>Notificação de aplicativo<span class="tag">NOTIFICACAO</span>', NOTA, 'gatilho'),
                             ('<details><summary>Marcar vários perfis de uma vez (toque longo)', LISTA, 'lista'),
                             ('<details><summary>“NÃO CASOU COM NENHUM PERFIL” na tela de recebimentos', PROBLEMA, 'problema')):
    i = s.find(marcador)
    if i < 0:
        feitos.append(nome + ' (novo)')
        continue
    # come um bloco </details> por vez: as notas novas tem varios <details> seguidos
    j = i
    while True:
        j = s.index('</div></details>\n', j) + len('</div></details>\n')
        if not s[j:].lstrip().startswith('<details>'):
            break
    s = s[:i] + s[j:]
    feitos.append(nome + ' (removido)')

# reinsercao nos mesmos tres lugares
for ancora, bloco, nome in (('</section>\n\n<section class="secao" id="s5">', NOTA, 'gatilho de notificacao'),
                            ('</section>\n<section class="secao" id="s4">', LISTA, 'lista de perfis'),
                            ('<h2><span class="num">18</span>', PROBLEMA, 'problema comum')):
    if bloco[:60] in s:
        feitos.append(nome + ' (ja)')
        continue
    if ancora == '<h2><span class="num">18</span>':
        i = s.index(ancora)
        j = s.index('</section>', i)
        s = s[:j] + PROBLEMA + s[j:]
    else:
        assert s.count(ancora) == 1, nome
        s = s.replace(ancora, bloco + ancora)
    feitos.append(nome)

ARQ.write_text(s, encoding='utf-8')
print('%d passos: %s' % (len(feitos), ', '.join(feitos)))
print('details:', s.count('<details>'), s.count('</details>'))
