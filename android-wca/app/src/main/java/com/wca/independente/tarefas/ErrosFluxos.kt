package com.wca.independente.tarefas

/**
 * Texto que vai na barra vermelha do editor e da tela de envio avulso.
 *
 * Os `require(...)` sem mensagem lançam exatamente "Failed requirement.", e a tela
 * repete `t.message` sem filtro: em 12/12, ao adicionar a tarefa "Encerrar chamada",
 * foi isso que o usuário leu no lugar de uma dica (print 09:19). Os requires do
 * caminho de salvamento ganharam mensagem própria; esta função é a rede de
 * proteção para qualquer require nu que ainda exista ou venha a existir, inclusive
 * os de `DecodificarImagem`, que nunca tiveram texto nenhum.
 */
internal fun textoErro(t: Throwable): String {
    val bruto = t.message?.take(240)?.trim().orEmpty()
    if (bruto.isEmpty() || bruto == "Failed requirement" || bruto == "Failed requirement.")
        return "A tarefa não foi aceita. Revise os campos dela; se continuar, remova a tarefa e adicione de novo."
    return bruto
}
