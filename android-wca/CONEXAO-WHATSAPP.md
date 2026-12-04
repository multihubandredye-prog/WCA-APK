# Conexão WhatsApp — levantamento inicial

No XML `W_C_A_API.prj.xml`, a tarefa `005-CONFIGURAR_SISTEMA [wca]` detecta `com.whatsapp` e `com.whatsapp.w4b`, e várias ações de código Java (incluindo `act20`, `act35`, `act51` e `act81`) fazem o fluxo guiado pela variável `wa_type` e pelo `pair_code` da resposta HTTP. O código consulta nós de acessibilidade, abre o pacote selecionado e procura textos de vinculação em idiomas diferentes. Essa análise é inicial: as ações e seus contextos devem ser lidos integralmente para equivalência, não apenas pelo nome.

O APK pode detectar os dois pacotes por `PackageManager` mediante declarações `<queries>` específicas, já adicionadas nesta prévia. Ainda **não** há seleção, pedido de código, abertura automática, serviço de acessibilidade ou clique. Uma futura implementação precisa explicar ao usuário o escopo do serviço, solicitar que ele o habilite conscientemente e funcionar somente após uma ação explícita. A seleção só deve oferecer pacotes detectados e tem que lidar com troca de tela, tradução, mudança de layout, timeout, cancelamento e código expirado. Não registrar nem enviar o código a terceiros; oferecer alternativa manual se a acessibilidade falhar. Não executar automação inesperadamente em segundo plano.

O comando atual inicia o binário via `/system/bin/linker64` a partir da pasta privada do Tasker. O APK não possui acesso a essa pasta; preparar uma cópia na pasta própria, nesta prévia, **não comprova que o Android permitirá executá-la**, nem inicia a API. Além disso, o build do FFmpeg da release atual contém referências ao caminho privado do Tasker. Runtime, ambiente, persistência, segurança, ciclo de vida e paths precisam de implementação e testes reais antes da conexão funcionar.

## Contratos HTTP identificados na Central

- Código: `GET /app/login-with-code?phone=...`, cabeçalhos `Authorization` e `X-Device-Id`, resposta `results.pair_code`; há renovação temporizada e acompanhamento do estado do dispositivo.
- QR: `GET /app/login`, mesmos cabeçalhos, resposta `results.qr_link` e `results.qr_duration`; também há verificação de conexão e cancelamento.

Essas requisições dependem de uma instância funcional da API e de um dispositivo criado. A prévia ainda não inicializa o processo Go nem disponibiliza os endpoints; não apresenta botões que finjam conectar. Além disso, um serviço de acessibilidade ainda precisa ser desenvolvido e explicitamente habilitado pelo usuário.
