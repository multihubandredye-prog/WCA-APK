# -*- coding: utf-8 -*-
"""1.1.117 -- a guia de ajuda conhece o que entrou desde 1.1.113.

A pagina `ajuda-wca.html` e' so' em portugues por construcao (AjudaWca.kt carrega o
arquivo cru, sem tr()); o que tem de estar certo e' o conteudo: o gatilho de notificacao
nao tinha UMA linha na guia, e a lista de perfis nunca falou de marcacao nem de
propriedades.
"""
import pathlib

ARQ = pathlib.Path('android-wca/app/src/main/assets/ajuda-wca.html')
s = ARQ.read_text(encoding='utf-8')
feitos = []


def inserir(antes, novo, nome):
    global s
    if novo[:60] in s:
        feitos.append(nome + ' (ja)')
        return
    if s.count(antes) != 1:
        raise SystemExit('ANCORA %dx em %s' % (s.count(antes), nome))
    s = s.replace(antes, novo + antes)
    feitos.append(nome)


GATILHO_NOTIFICACAO = """<details><summary>Notificação de aplicativo<span class="tag">NOTIFICACAO</span><span class="seta">›</span></summary><div class="corpo">
<p>Dispara quando um aplicativo do aparelho posta uma notificação. Não passa por WhatsApp nem pela API: é o próprio Android entregando o aviso ao WCA.</p>
<span class="alerta">Precisa do acesso em <b>Ajustes &gt; Aplicativos &gt; Acesso especial &gt; Aplicativos de notificação</b>, ligado para o WCA. Sem isso o sistema não entrega nada e nenhum perfil desse tipo roda — a tela avisa no cartão do gatilho. Depois de atualizar o APK o Android costuma parar de entregar: o WCA pede a reconexão sozinho ao abrir, e o cartão mostra se está conectado agora.</span>
<ul>
<li><b>SELECIONAR APLICATIVO:</b> grade com o ícone de cada aplicativo instalado — nada de digitar nome ou pacote. O interruptor <b>todos os aplicativos</b> mostra também os que só postam aviso e nunca aparecem na launcher.</li>
<li><b>Onde procurar / Comparação / Texto:</b> procure no título, no corpo ou nos dois. <b>Texto vazio = qualquer notificação daquele aplicativo</b> aciona o perfil.</li>
<li><b>Só notificações novas:</b> aciona uma vez por conteúdo. O Android re-posta o mesmo aviso a cada mudança (um chat que atualiza o resumo, um download que anda); desligado, o perfil também roda nesses re-postes. É filtro de <i>conteúdo que mudou</i> — não é filtro de “só mensagem de verdade”.</li>
<li><b>Ignorar o resumo do grupo:</b> o Android junta os avisos de um mesmo chat numa linha separada (“Divulgação 02”, “7 novas mensagens”). Essa linha muda de texto a cada mensagem, então passa em <i>Só notificações novas</i> e acionava o perfil uma segunda vez por conversa. Ligado, o resumo fica de fora e só as mensagens acionam.</li>
<li><b>AVISOS RECEBIDOS PELO WCA:</b> os últimos cinco avisos que o celular entregou ao WCA, com o resultado de cada um. É o que responde “o WCA recebeu e não fez nada”.</li>
</ul>
<p>Nas tarefas use <code>{notif_app}</code>, <code>{notif_pacote}</code>, <code>{notif_titulo}</code>, <code>{notif_texto}</code>, <code>{notif_sub}</code>, <code>{notif_linhas}</code>, <code>{notif_categoria}</code>, <code>{notif_grupo}</code>, <code>{notif_hora}</code>, <code>{notif_data}</code> e <code>{notif_data_hora}</code>. Na tarefa <b>Flash de teste</b> do perfil dá para escrever o título e o texto do cartão — com o texto vazio o cartão mostra a lista automática das variáveis.</p>
</div></details>
"""
inserir('</section>\n\n<section class="secao" id="s5">', GATILHO_NOTIFICACAO, 'gatilho de notificacao na secao 4')

LISTA = """<details><summary>Marcar vários perfis de uma vez (toque longo)<span class="seta">›</span></summary><div class="corpo">
<p>Com muitos perfis na lista, segure o dedo sobre um deles por cerca de meio segundo. A linha entra em <b>marcação</b>: os botões de EDITAR e EXCLUIR somem e aparece a barra <b>“N SELECIONADOS”</b> com <b>ATIVAR</b>, <b>DESATIVAR</b> e <b>EXCLUIR</b>.</p>
<ul>
<li>Toque nos outros perfis para somar; toque de novo para tirar.</li>
<li>Arrastar a lista com o dedo rola a tela e <b>não</b> marca nada.</li>
<li><b>EXCLUIR</b> pede confirmação uma vez só para o lote (as mensagens do WhatsApp não são afetadas) e o salvar é um só para todos.</li>
<li>Para sair da marcação use o <b>botão voltar</b> do Android: ele desfaz a marcação primeiro e só fecha a janela depois.</li>
<li>Perfis sem texto de tarefa não podem ser ligados: a barra avisa um por um, como faz o interruptor da linha.</li>
</ul>
</div></details>
<details><summary>Propriedades do perfil: tempo de espera e comentários<span class="seta">›</span></summary><div class="corpo">
<p>Cada linha da lista de perfis tem o ícone de <b>relógio</b> — as propriedades daquele perfil, não do aplicativo.</p>
<ul>
<li><b>Tempo de espera (segundos):</b> casou o gatilho, o WCA espera esse tempo antes de rodar as tarefas. <b>0 = roda na hora.</b> Máximo de uma hora. É o “Tempo de espera” do Tasker, mas por perfil.</li>
<li>A espera <b>não</b> vale para o horário agendado — ali a hora marcada já é o atraso. Ela também nunca segura as outras conversas: quem está esperando fica fora da fila do motor.</li>
<li>Num perfil de notificação, enquanto o perfil espera a trilha do cartão mostra <b>AGUARDANDO O TEMPO</b> e depois é atualizada com o resultado.</li>
<li><b>Comentários:</b> uma nota sua, guardada no perfil. Não muda nada no que o perfil faz, não é variável e não reinicia nada em andamento.</li>
<li>O tempo marcado aparece na lista, junto do nome: <code>espera 45 s</code>, <code>espera 1.5 min</code>, <code>espera 2 h</code>.</li>
</ul>
</div></details>
"""
inserir('</section>\n<section class="secao" id="s4">', LISTA, 'lista de perfis na secao 3')

PROBLEMA = """<details><summary>“NÃO CASOU COM NENHUM PERFIL” na tela de recebimentos<span class="seta">›</span></summary><div class="corpo">
<p>Significa que o evento chegou ao WCA, mas nenhum perfil ativo aceitou aquele evento — não é erro de rede nem mensagem perdida. No gatilho de notificação as causas mais comuns são:</p>
<ul>
<li><b>É o resumo do grupo</b> (“7 novas mensagens”): a linha que o Android junta, não uma mensagem. Ligando <b>Ignorar o resumo do grupo</b> no gatilho ela para de aparecer como aviso perdido.</li>
<li><b>É re-postagem</b> do mesmo aviso com <b>Só notificações novas</b> ligado.</li>
<li>O <b>perfil está desligado</b> (interruptor da lista), o gatilho aponta para outro aplicativo, ou o <b>texto procurado</b> não está no campo escolhido.</li>
<li><b>Fora da faixa de dias e horários</b> do perfil.</li>
</ul>
<p>Na trilha <b>AVISOS RECEBIDOS PELO WCA</b> cada linha tem uma marca pequena quando for o caso: <b>resumo</b> (era a linha do grupo) ou <b>reposta</b> (o mesmo conteúdo outra vez). Os rótulos são: <b>EXECUTOU</b>, <b>NADA EXECUTOU</b> (casou, mas nenhuma tarefa rodou), <b>NÃO CASOU COM NENHUM PERFIL</b>, <b>JÁ RODOU ANTES</b> (o mesmo evento chegou duas vezes), <b>AGUARDANDO O TEMPO</b> (o perfil está no tempo de espera), <b>WCA INDISPONÍVEL</b>, <b>WCA OCUPADO</b> (fila cheia) e <b>ERRO NO WCA</b>.</p>
</div></details>
"""
i18 = s.index('<h2><span class="num">18</span>')
fim18 = s.index('</section>', i18)
if 'NÃO CASOU COM NENHUM PERFIL” na tela' not in s:
    s = s[:fim18] + PROBLEMA + s[fim18:]
    feitos.append('problema comum da trilha')
else:
    feitos.append('problema comum da trilha (ja)')

ARQ.write_text(s, encoding='utf-8')
print('%d passos: %s' % (len(feitos), ', '.join(feitos)))
