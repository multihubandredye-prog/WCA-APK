# Conselho antes de mexer no editor de regras (12/12/2026)

Nada de código foi modificado neste ponto. Isto é a resposta à pergunta
"pesquisa na web como é feito um atendimento desse e como os aplicativos fazem esse modelo e qual a
recomendação". As afirmações sobre o nosso app vêm do arquivo `app/src/main/assets/tarefas-editor.html`
conferido hoje, com o número da linha.

## 1. O diagnóstico: por que está confuso

O editor já é uma árvore. O que não é uma árvore é o **rótulo**.

| O que você vê | Por quê (linha do `tarefas-editor.html` de hoje) |
| --- | --- |
| Criar algo dentro da Regra 5 gera "Regra 15", "Regra 20" | `numeroDoCard` devolve a posição do card no array **plano** `f.etapas` + 1 (linha 917). O número é endereço de memória, não nível do menu. |
| Todo lugar usa a palavra "Regra" | `rotuloCard` = `"Regra " + numeroDoCard + " · " + nome` (linha 919) e é a **mesma** função no título da tela, na lista, nos seletores "Ir para" (linhas 1680 e 2207), no Mapa do atendimento (linha 931) e nas mensagens de erro. |
| O botão do submenu diz `+ ADICIONAR REGRA` | Linha 2174 — dentro da tela de uma regra, o botão que cria um **filho** tem a mesma etiqueta do FAB que cria uma raiz. Daí não dá para saber onde a coisa vai cair. |
| A trilha existe, mas é secundária | Já há `Nível N · Regra 1 › Opção…` (linha 1658, com `trilhaCaminho` na linha 1577 e `nivelInterno` na 1578). O modelo de escopo está pronto no app; ele só não é o nome principal das coisas. |

Ou seja: o problema não é a estrutura de dados (que já é `interno:true` pendurado num `destino`), é
que a numeração global faz duas telas diferentes mostrarem números que não se relacionam com nada.

## 2. Como os outros fazem (o que a pesquisa deu)

**O próprio WhatsApp não permite o que fazemos hoje.** O catálogo da Meta tem exatamente três
escopos nomeados — Catálogo → Coleções → Itens — e a mensagem de lista interativa é limitada a
10 seções com 10 linhas, título de linha com até 24 caracteres: você **lista** as categorias e um
toque abre o que tem dentro. ([developers.facebook.com — Catalogs overview](https://developers.facebook.com/docs/whatsapp/business-management-api/catalogs/),
[whatchimp — WhatsApp menu card](https://whatchimp.com/uncategorized/whatsapp-menu-card/),
[chatmitra — WhatsApp Business catalog](https://chatmitra.com/blog/whatsapp-business-catalog/)).
Implementações reais de cardápio no WhatsApp seguem o mesmo desenho: uma lista de categorias, os
pratos abrem dentro, e as ações ficam em no máximo 3 botões
([triggerall](https://triggerall.com/blog/build-whatsapp-chatbot-restaurant-orders/)).

**Cardápio é o modelo mental do seu usuário, e a regra dele é "5 a 7".** A pesquisa de menu-engineering
é unânime: 5–7 categorias com 5–7 itens cada; "mais de sete é demais, cinco é ótimo, três é mágico"
(Gregg Rapp, [BBC Future](https://www.bbc.com/future/article/20171120-the-secret-tricks-hidden-inside-restaurant-menus)).
Quando uma categoria passa de sete itens, a orientação é **dividir em subcategoria dentro do mesmo
cabeçalho**, e não criar mais uma categoria no topo ([UpMenu](https://www.upmenu.com/blog/menu-categories/),
[Platoo](https://platoo.io/blog/ux-psycology/)) — é literalmente o "um dentro do outro" que você
descreveu. No celular cabem ~1,5 categoria por tela ([UpMenu](https://www.upmenu.com/blog/menu-categories/)),
o que confirma um nível por tela, que já é como o editor se comporta desde a 1.1.87.
A base disso é o experimento da geleia (Iyengar & Lepper): 24 opções atraem mais gente, mas convertem
3% contra 30% de 6 opções.

**Chatbot impõe teto de profundidade e sempre deixa saída.** Os números: 40–50% de abandono entre o
3º e o 4º nível, 3–4 botões por pergunta e o resto atrás de "Outra coisa"
([LiveChatAI](https://livechatai.com/blog/chatbot-decision-tree)); "acima de 3–4 níveis de menu o
usuário desiste — se o caminho precisa de mais, troque o menu por uma pergunta aberta, não adicione
menu" ([Botnation](https://botnation.ai/en/designing-a-chatbot/)); ramificar de 2 em 2 ou 3 em 3,
porque "o menu de 9 opções" é o anti-padrão com nome
([Chatbotscape](https://chatbotscape.com/academy/chatbot-conversation-flow)); um nível por vez,
*progressive disclosure* ([ParallelHQ](https://parallelhq.com/blog/chatbot-ux-design)); depois de
cada resposta **voltar ao menu**, todo ramo tem saída, nunca terminar um ramo só com explicação
([Tidio](https://tidio.com/blog/chatbot-flowchart)); no editor, agrupar e nomear por convenção, uma
automação por objetivo ([ManyChat Help](https://help.manychat.com/hc/en-us/articles/14281166306332-How-to-build-a-Manychat-automation),
[LikeMad](https://livelikemad.co/manychat-organization-4-simple-steps-to-streamline-your-automations/)).

## 3. A recomendação

**Três escopos com numeração local. O identificador interno continua plano e invisível.**

1. **Raiz = `Regra N`** — N é a posição entre as raízes (`blocosVisiveis`), não entre todas as etapas.
   Uma regra = uma tela, com o voltar subindo um degrau (já vale desde a 1.1.87) e o FAB só aqui.
2. **Dentro da regra = `Opção N`** — N recomeça em 1 em cada regra. `Regra 5 › Opção 1`, nunca
   `Regra 15`.
3. **Dentro da opção = `Submenu N`** — outra vez contado no pai. Pode ir até onde você quiser
   (o nível livre que a 1.1.87 permitiu está preservado).
4. **Quem escolhe o pai é a tela que está aberta**, não o contador: criar nunca mergulha. Os botões
   mudam de nome conforme o escopo — `+ ADICIONAR REGRA` na lista, `+ ADICIONAR OPÇÃO` dentro da
   regra, `+ ADICIONAR SUBMENU` dentro da opção — e o card novo aparece ali, na lista em que você
   está; tocar nele é que abre a tela dele. Isso resolve o "adiciono submenu e ele cai dentro do
   filho que eu acabei de criar" (sua queixa de 11/12, 09:24).
5. **Rótulo com contexto só onde falta contexto**: dentro da tela, o card diz `Opção 2 · IMÃ DE
   GELADEIRA`; na lista de destinos ("Ir para"), o card diz `Regra 1 › Opção 2 · IMÃ DE GELADEIRA`.
   É o `trilhaCaminho` (linha 1577) que já existe, promovido a rótulo nos seletores.
6. **Aviso, nunca bloqueio.** Passou de 7 opções visíveis numa tela, uma nota amarela: "mais de 7 o
   cliente começa a pular seções — divida em submenu". Chegou no 4º nível, outra nota: "no 4º nível
   metade das pessoas desiste". Salvar sempre salva, e nada é obrigado a preencher todos os níveis
   (sua regra de 11/12, 13:04).
7. **Toda folha tem saída**: cada card terminado precisa de mensagem + ação ou entrega para humano —
   é o que a pesquisa de chatbot diz ser o erro nº 1, e é o que o `Mapa do atendimento` pode passar a
   marcar em vermelho.

**Custo da mudança:** quase nada no dado, quase tudo numa função. `opcoes[].destino` já aponta por
`id()`, então perfis existentes não migram nada. A mudança real é `numeroDoCard` (linha 917) virar
"posição dentro do pai" e `rotuloCard` (linha 919) escolher a palavra pelo `nivelInterno` (linha 1578).
Como tudo — título da tela, lista, seletores, mapa, erros — passa por `rotuloCard`, um ponto corrige
as cinco superfícies.

**O que isso não muda:** o formato da mensagem no WhatsApp, o motor de fluxo, os limites de 200 cards
e 50 respostas, o lugar do `+ ADICIONAR REGRA` no fim da lista (seu GIF de 11/12, 08:34), nem a tela
por regra.

## 4. O que eu descartei e por quê

- **Reindentar a lista plana mantendo `Regra N` global** — o número continuaria sem dizer nada sobre
  onde a coisa está; é o defeito atual com cosmetics.
- **Desdobrar todos os níveis numa página só** — você rejeitou no GIF de 11/12, e no celular não cabe
  (~1,5 categoria por tela, UpMenu).
- **Adotar o vocabulário do catálogo (Menu → Seção → Item)** — é o mais fiel ao WhatsApp, mas no
  editor "regra" já é a palavra do app em ~40 chaves e no nome do arquivo (`tarefas-editor`); trocar
  tudo para ganhar três rótulos criaria confusão nova em vez de tirar a existente.
- **Numeração decimal de caminho (`1.2.3`)** — resolve o escopo, mas o usuário do bot não vê menu
  assim; serve como opção de rótulo nos seletores de destino, não na tela.
