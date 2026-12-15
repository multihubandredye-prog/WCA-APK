# -*- coding: utf-8 -*-
"""1.1.120 -- os casos medidos na JVM e a guarda do que o kotlin escreve."""
import pathlib

passos = []
T = pathlib.Path('android-wca/tools/tarefas-tests/TesteResumoGrupo.java')
s = T.read_text(encoding='utf-8')

CASOS = '''        System.out.println("PARECE RESUMO - a marca do Android sozinha nao basta (16/12, 18:08)");

        // O caso do aparelho: um Xiaomi que agrupa por conversa marca toda mensagem de chat
        // como grupo. A chave ligada passava a calar o perfil inteiro.
        check(!MotorFluxo.pareceResumo(true, "Mari Da Garimpei", "Boa noite!"),
              "mensagem normal com a marca de grupo do sistema nao e' resumo");
        check(!MotorFluxo.pareceResumo(true, "Uber", "Seu motorista chegou"),
              "aviso de aplicativo qualquer passa reto pela chave");
        check(!MotorFluxo.pareceResumo(true, "Grupo", "Paguei as 3 mensagens do grupo"),
              "frase com numero no meio nao e' contagem");

        // As formas que o resumo toma, de idioma a idioma.
        check(MotorFluxo.pareceResumo(true, "Divulgação 02", "7 novas mensagens"), "a contagem em portugues");
        check(MotorFluxo.pareceResumo(true, "Divulgação 02", "Novas mensagens: 7"), "a contagem com o numero depois");
        check(MotorFluxo.pareceResumo(true, "Grupo", "3 new messages"), "ingles");
        check(MotorFluxo.pareceResumo(true, "Grupo", "5 nuovi messaggi"), "italiano");
        check(MotorFluxo.pareceResumo(true, "Grupo", "7 новых сообщений"), "russo");
        check(MotorFluxo.pareceResumo(true, "Grupo", "8 neue Nachrichten"), "alemao");
        check(MotorFluxo.pareceResumo(true, "Grupo", "2 nouveaux messages"), "frances");
        check(MotorFluxo.pareceResumo(true, "Grupo", "+99 mais"), "o contador estourado");
        check(MotorFluxo.pareceResumo(true, "Grupo", "Conteúdo oculto"), "resumo com o conteudo escondido");
        check(!MotorFluxo.pareceResumo(true, "Grupo", ""),
              "sem texto, um titulo que nao e' contagem nao vira resumo (o nome do chat fica de pe)");
        check(!MotorFluxo.pareceResumo(true, "Divulgação 02", "…"),
              "so' reticencia nao prova nada: o seguro e' deixar o aviso passar");
        check(!MotorFluxo.pareceResumo(false, "Grupo", "7 novas mensagens"),
              "sem a marca do Android nada e' resumo: mensagem individual nunca e' calada");

        // O filtro do gatilho continua lendo o campo "grupo": o que mudou foi quem escreve nele.
        // Aqui e' o contrato do ouvinte reconstituido: marca crua + texto -> campo grupo.
        String titulo = "Mari Da Garimpei", corpo = "Boa noite!";
        Map<String, String> marcado = aviso(titulo, corpo,
            MotorFluxo.pareceResumo(true, titulo, corpo) ? "true" : "false");
        check(MotorFluxo.notificacaoCasa(g(true), "com.whatsapp", marcado),
              "a chave ligada nao deixa o perfil mudo no aparelho que agrupa por conversa");
        Map<String, String> resumoReal = aviso("Divulgação 02", "7 novas mensagens",
            MotorFluxo.pareceResumo(true, "Divulgação 02", "7 novas mensagens") ? "true" : "false");
        check(!MotorFluxo.notificacaoCasa(g(true), "com.whatsapp", resumoReal),
              "o resumo de verdade continua de fora");

'''
fim = '        System.out.println(erros == 0 ? "RESUMO DE GRUPO OK"'
if 'PARECE RESUMO' in s:
    passos.append('TesteResumoGrupo.java (ja)')
else:
    assert s.count(fim) == 1, 'a ancora do fim mudou'
    T.write_text(s.replace(fim, CASOS + fim, 1), encoding='utf-8')
    passos.append('TesteResumoGrupo.java: %d casos novos' % CASOS.count('check('))

P = pathlib.Path('android-wca/tools/test_notificacao_ocorrencia.py')
p = P.read_text(encoding='utf-8')
NOVO = '''    def test_o_resumo_do_grupo_nao_e_so_a_marca_do_android(self):
        # 16/12, 18:08, no aparelho: "mesmo as notificacoes normais que tao chegando nao tao
        # ativando o perfil ... quando eu desmarcou comecou a exibir o flash". O Xiaomi marca
        # todo aviso de chat como grupo, entao a chave ligada (padrao desde o 1.1.119) calava
        # o perfil inteiro. A palavra final passou a ser do nucleo, onde isso e' medido.
        self.assertIn('MotorFluxo.pareceResumo(runCatching { sbn.isGroup }', APP,
                      'o ouvinte voltou a escrever a marca crua do Android no campo grupo')
        self.assertNotIn('"grupo" to (if (runCatching { sbn.isGroup }', APP, 'sobrou a marca crua no mapa')
        for chamada in ('public static boolean pareceResumo(boolean marcadoGrupo, String titulo, String texto)',
                        'if (!marcadoGrupo) return false;', 'if (vistas == 0) return false;',
                        'if (!VOCAB_RESUMO.contains(parte)) return false;', 'return temNumero || soOculta;'):
            self.assertIn(chamada, MOTOR, 'o nucleo perdeu a decisao do resumo: %s' % chamada[:40])
        # e o filtro do gatilho continua lendo o campo, nao a marca
        self.assertIn('g.notificacaoSemGrupo && "true".equals(campo(campos, "grupo"))', MOTOR)

'''
alvo = 'class FlashMaleavelTest(unittest.TestCase):'
if 'test_o_resumo_do_grupo_nao_e_so_a_marca_do_android' in p:
    passos.append('test_notificacao_ocorrencia.py (ja)')
else:
    assert p.count(alvo) == 1, 'a classe do flash mudou de nome'
    P.write_text(p.replace(alvo, NOVO + alvo, 1), encoding='utf-8')
    passos.append('test_notificacao_ocorrencia.py: guarda do resumo composto')

print('%d passos:\n  %s' % (len(passos), '\n  '.join(passos)))
