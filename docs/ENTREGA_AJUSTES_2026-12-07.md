# Entrega local — Vita Fortis — 07/12/2026

Base conferida: `main`, commit `e5c52da`. Sem commit, push, deploy, alteração de serviço ou banco externo. `frontend/alternativo` continua em `e11e55d7cb4d87c0c62b25ac1accbc3ea7b6d038`. Foram preservadas as alterações anteriores do README e de `FlywayRealDatabaseSafetyTest.java`.

## Implementação e reprodução

| Pedido | Comportamento entregue | Evidência |
| --- | --- | --- |
| Logo e identidade | Arquivo JPG original anexado, sem redesenho ou corte, no cabeçalho e nas duas posições do rodapé. Banner com texto e fundo à esquerda, contraste e altura móvel. Catálogo, produto e vitrines compartilham superfícies escuras, amarelo, tipografia e componentes existentes. | Capturas antes/depois em 1440/390 px. SHA-256 da cópia idêntico ao anexo: `94E245EC1ECD689E85E70C244E9925FB296250E3A5883DE53011DB4744A43591`. |
| Ordem e conteúdo da Home | Salvar conteúdo deixa a posição sob responsabilidade do endpoint de ordem. Salvar um bloco também persiste a ordem pendente. Reordenar conserva os rascunhos de outros blocos. Falha de salvamento mantém os campos. Uma resposta pública vazia representa seções desativadas e não reativa os padrões. Institucional permanece no card fixo do rodapé, com editor e visibilidade correspondentes. | Reprodução anterior de ordem esperada 20, recebida 60 em `output/home-order-before-actual.log`. Testes de serviço, API e navegador após edição/reordenação/recarga. |
| Vídeo e rodapé | Capa, arquivo/URL e aviso separados. Capa até 5 MB. Vídeo MP4/WebM com limite consultado do servidor, inicialmente 25 MB. Validação de conteúdo, tipo, extensão e tamanho. Persistência de bytes no banco e leitura com HTTP Range/206. Nove rótulos de Ajuda e políticas editáveis, mantendo os destinos e textos legais. | Upload real em H2, reprodução pública após recarga em desktop/celular. Testes de limites e permissões. Rodapé anônimo conferido após recarga. |
| SAC | Revisão e abertura do WhatsApp junto ao formulário do motivo. Canal ausente explicado e somente contatos configurados aparecem como ações. Informação de que recusa/cancelamento não confirma estorno. Pedidos obtidos da sessão e nenhum comando financeiro no fluxo de atendimento. | 16 motivos, privacidade, FAQ e URLs verificados com API simulada. Teste React/Spring/H2 de pedido, vinculação e acesso negado a outro cliente. Links inspecionados sem envio ou ligação. |
| Senhas | Política central de 15–256 caracteres Unicode normalizados em NFC, com frases e colagem. Lista offline de senhas comuns/comprometidas. Novos hashes PBKDF2-SHA256, BCrypt anterior continua verificável. Cadastro, redefinição, conta e criação de colaborador compartilham a regra. | Endpoint anterior aceitou senha de nove caracteres. Testes de senha curta/comum, frase Unicode longa, sufixo após 72 bytes, BCrypt legado, redefinição com token e login posterior. UI em 1440/390 px. |
| Checkout e Pix | Endpoint autenticado informa `LOCAL_SIMULADO`, `PAGBANK_SANDBOX` ou `INDISPONIVEL` sem retornar credenciais. Aviso acompanha o modo real. Cartão sandbox exige chave pública e formulário antes da confirmação. QR e copia e cola recebidos do provedor são persistidos e recuperados por pedido pendente. QR ausente tem mensagem explícita. Gateway local não cria QR funcional nem aprovação. | Testes de cliente PagBank com HTTP simulado, serviço e API H2. UI com chave presente/ausente e modos local/indisponível. Pedido local simulado criado pelo navegador. Aceite final no sandbox continua pendente. |
| Sessão durante recarga | Consulta de sessão antiga não sobrescreve login/logout atual. Falha transitória não remove o estado local; 401/403 continuam encerrando a sessão local. Proteção das APIs permanece no Spring. | Reprodução determinística falhou antes da correção. `auth-session-race.mjs` passou após a correção, incluindo HTTP 401. E2E integrado passou em ambas as larguras. |

## Banco e configuração

- **V9** amplia `usuario.senha` de 60 para 255 caracteres para o hash versionado, preservando os hashes anteriores.
- **V10** adiciona `home_secao.video_url`, `home_rodape` com os rótulos atuais e `home_video` com mídia persistente em LONGBLOB.
- **V11** adiciona `pedido.pix_copia_e_cola` e `pedido.pix_qr_code_url`, ambos opcionais. Pedidos antigos sem esses dados mostram a indisponibilidade do QR até uma consulta válida ao provedor.
- Flyway foi exercitado até V11 em H2 isolado, incluindo preservação do hash anterior e segunda execução sem reaplicar migrações. MySQL real e migrações no serviço externo não foram executados nesta entrega.
- `HOME_VIDEO_MAX_BYTES=26214400`, `UPLOAD_MAX_FILE_SIZE=26MB`, `UPLOAD_MAX_REQUEST_SIZE=27MB` estão preparados em configuração e no `render.yaml` local. O limite de vídeo admite até 50 MB e deve ser acompanhado pelos limites multipart e pela capacidade do banco/aplicação.
- Vídeo no banco evita dependência do disco efêmero. Para mídia longa ou muitos arquivos, prefira URL HTTPS de armazenamento autorizado. Não houve teste de carga de vídeos grandes ou limpeza automática de uploads sem referência.
- A lista offline deriva das entradas com 15+ caracteres do NCSC Top 100k via SecLists, com hashes e fonte registrados em `src/main/resources/seguranca/`. Ela não representa todos os vazamentos e requer manutenção periódica. Nenhuma senha de usuário é enviada a terceiros.
- Depois do primeiro hash PBKDF2 gravado, qualquer versão usada em rollback precisa reconhecer o formato novo e o BCrypt anterior.
- Publicação futura requer backup e ensaio das migrações no MySQL alvo, conferência dos limites e configuração do sandbox. O `render.yaml` foi conferido pela referência oficial; validação pela CLI e aplicação no Render não foram executadas.

## Comandos e resultados

Executados na raiz ou em `frontend`, conforme o caminho:

| Comando | Resultado |
| --- | --- |
| `mvnw.cmd "-Dtest=PedidoPagamentoEstoqueTest,PixPresentationIntegrationTest,AtendimentoIntegrationTest,HomeEditorIntegrationTest,HomeSecaoServiceTest,FlywaySafetyTest,SenhaIntegrationTest" test` | Passou: 32 testes, zero falhas/erros. |
| `mvnw.cmd test` | Passou: 129 testes, zero falhas/erros, quatro ignorados. |
| `pnpm.cmd lint` | Passou no código final. |
| `pnpm.cmd build` | Passou. Gerados em `frontend/dist`: `index-DNKUfu1Z.css` e `index-CJQSyvRo.js`. |
| `node tests/visual-identity.mjs` | Passou 1440/390 px, Home padrão/admin, catálogo, produto e SAC, sem overflow. API simulada para comparação visual. |
| `node tests/home-editor.mjs` | Passou 1440/390 px: ordem, edição, rascunho, falha, recarga, limites de upload, vídeo reproduzível e rodapé anônimo. API simulada e MP4 CC0 de teste. |
| `node tests/support.mjs` | Passou 1440/390 px: 16 motivos, FAQ, contatos, políticas e bloqueio de dados sensíveis. API simulada. |
| `node tests/payment-support-local.mjs` | Passou 1440/390 px: SDK/chave simulados, criptograma sem dados brutos, ausência de chave, modos local/indisponível, Pix após reload e SAC contextual. |
| `node tests/password-ui.mjs` | Passou 1440/390 px: senha fraca bloqueada, frase preservada, login legado e formulário de redefinição. API simulada. |
| `node tests/auth-session-race.mjs` | Passou: falha de rede preserva usuário; HTTP 401 remove o estado local. |
| `node tests/local-integrated.mjs` | Passou 1440/390 px com React, Spring e H2 reais: Home salva/reordenada, upload e reprodução de MP4 persistido, rodapé sem sessão, login, checkout LOCAL SIMULADO, SAC e isolamento de pedidos/admin. |
| `node tests/catalog-race.mjs` | Passou desktop/móvel: busca, erros, filtros, limpeza e paginação. |
| `node tests/api-resilience.mjs` | Passou recuperação após 503 simulado. |
| `git diff --check` | Passou. |

O teste integrado usa somente localhost com H2 descartável, perfil `homologacao`, e-mail desligado e `PAGBANK_SANDBOX_ENABLED=false`. O servidor foi iniciado com limites multipart de 26/27 MB e DevTools restart desligado. A fixture de vídeo é a flor CC0 da MDN, utilizada apenas nos testes. Informe `HOME_VIDEO_FIXTURE` para usar outro arquivo local. Os scripts de navegador usam `QA_URL`; a revisão foi executada em `http://127.0.0.1:5197`.

Ocorreram falhas intermediárias de fixtures/seletores e da configuração inicial do servidor de teste, corrigidas antes dos resultados acima. O primeiro servidor com recursos de teste carregava o limite multipart padrão de 1 MB; o ensaio final usou explicitamente os limites preparados para a aplicação. A falha de sessão reproduzida recebeu correção no código e teste de regressão.

## Evidências e limites

- `output/ajustes-locais-2026-12-07/`: capturas `antes-*` e `depois-*`, capturas integradas de rodapé/vídeo/SAC, `direcionados.log`, `maven-completo.log`, `integrado-final.log` e evidência de senhas.
- `output/home-editor-2026-12-07/`: editor em 1440/390 px, vídeo público, rótulos, `browser-results.log` e fixture MP4. Recortes do editor ocultam superfícies fixas apenas durante a captura para evitar sobreposição.
- Não testado: gateway sandbox real, chave/credenciais do serviço Render, Pix final, confirmação de estorno no PagBank, envio/recebimento de WhatsApp, ligações, caixas de e-mail, carga de vídeos grandes e migrações MySQL externas.
- Não houve alteração de preços, estoque, pedido ou contato real. Os pedidos e configurações do E2E foram gravados somente no H2 descartável. As páginas legais não foram editadas.
- Bundles de `src/main/resources/static` permanecem sem alterações. O build foi gerado automaticamente somente em `frontend/dist`.

Referências verificadas: [NIST SP 800-63B — senhas](https://pages.nist.gov/800-63-4/sp800-63b.html#passwordver), [PagBank — pedido Pix](https://developer.pagbank.com.br/reference/criar-pedido-com-qr-code-pix-v2), [Render — Blueprint](https://render.com/docs/blueprint-spec).

## Arquivos

O inventário abaixo foi produzido a partir do diff e dos arquivos novos. `FlywayRealDatabaseSafetyTest.java` já estava alterado antes desta tarefa e foi preservado. O README recebeu uma seção nova, conservando seu conteúdo anterior.

- `docs/ENTREGA_AJUSTES_2026-12-07.md`
- `frontend/public/assets/imagens/logo-vita-fortis-original.jpg`
- `frontend/src/app/AuthContext.tsx`
- `frontend/src/components/HomeSectionsAdmin.tsx`
- `frontend/src/components/Layout.tsx`
- `frontend/src/data/homeContent.ts`
- `frontend/src/pages/AccountPage.tsx`
- `frontend/src/pages/AdminPage.tsx`
- `frontend/src/pages/AuthPage.tsx`
- `frontend/src/pages/CartPage.tsx`
- `frontend/src/pages/HomePage.tsx`
- `frontend/src/pages/OrdersPage.tsx`
- `frontend/src/pages/SupportPage.tsx`
- `frontend/src/services/api.ts`
- `frontend/src/services/payment.ts`
- `frontend/src/styles/global.css`
- `frontend/src/styles/support.css`
- `frontend/src/types/api.ts`
- `frontend/src/utils/passwordPolicy.ts`
- `frontend/tests/auth-session-race.mjs`
- `frontend/tests/home-editor.mjs`
- `frontend/tests/local-integrated.mjs`
- `frontend/tests/password-ui.mjs`
- `frontend/tests/payment-support-local.mjs`
- `frontend/tests/visual-identity.mjs`
- `README.md`
- `render.yaml`
- `src/main/java/VitaFortis/demo/config/EncoderSenha.java`
- `src/main/java/VitaFortis/demo/config/SecurityConfig.java`
- `src/main/java/VitaFortis/demo/exception/GlobalExceptionHandler.java`
- `src/main/java/VitaFortis/demo/v1/controller/HomeRodapeController.java`
- `src/main/java/VitaFortis/demo/v1/controller/HomeSecaoAdminController.java`
- `src/main/java/VitaFortis/demo/v1/controller/HomeVideoController.java`
- `src/main/java/VitaFortis/demo/v1/controller/PedidoController.java`
- `src/main/java/VitaFortis/demo/v1/dto/AlteracaoSenhaDto.java`
- `src/main/java/VitaFortis/demo/v1/dto/HomeRodapeDto.java`
- `src/main/java/VitaFortis/demo/v1/dto/HomeSecaoDto.java`
- `src/main/java/VitaFortis/demo/v1/dto/RecuperacaoSenhaConfirmacaoDto.java`
- `src/main/java/VitaFortis/demo/v1/dto/Usuario/UsuarioRequestDto.java`
- `src/main/java/VitaFortis/demo/v1/entity/HomeRodape.java`
- `src/main/java/VitaFortis/demo/v1/entity/HomeSecao.java`
- `src/main/java/VitaFortis/demo/v1/entity/HomeVideo.java`
- `src/main/java/VitaFortis/demo/v1/entity/Pedido.java`
- `src/main/java/VitaFortis/demo/v1/entity/Usuario.java`
- `src/main/java/VitaFortis/demo/v1/repository/HomeRodapeRepository.java`
- `src/main/java/VitaFortis/demo/v1/repository/HomeVideoRepository.java`
- `src/main/java/VitaFortis/demo/v1/service/HomeRodapeService.java`
- `src/main/java/VitaFortis/demo/v1/service/HomeSecaoService.java`
- `src/main/java/VitaFortis/demo/v1/service/HomeVideoService.java`
- `src/main/java/VitaFortis/demo/v1/service/PedidoService.java`
- `src/main/java/VitaFortis/demo/v1/service/PoliticaSenha.java`
- `src/main/java/VitaFortis/demo/v1/service/RecuperacaoSenhaService.java`
- `src/main/java/VitaFortis/demo/v1/service/UsuarioService.java`
- `src/main/resources/application.properties`
- `src/main/resources/db/migration/V10__home_video_e_rotulos_rodape.sql`
- `src/main/resources/db/migration/V11__persiste_pix_pendente.sql`
- `src/main/resources/db/migration/V9__amplia_hash_senha_usuario.sql`
- `src/main/resources/seguranca/senhas-comuns.sha256`
- `src/test/java/VitaFortis/demo/v1/controller/HomeEditorIntegrationTest.java`
- `src/test/java/VitaFortis/demo/v1/controller/HomologacaoFluxosIntegrationTest.java`
- `src/test/java/VitaFortis/demo/v1/controller/PixPresentationIntegrationTest.java`
- `src/test/java/VitaFortis/demo/v1/controller/SenhaIntegrationTest.java`
- `src/test/java/VitaFortis/demo/v1/repository/DestinoCashbackMigrationTest.java`
- `src/test/java/VitaFortis/demo/v1/repository/FlywayIsolatedMysqlTest.java`
- `src/test/java/VitaFortis/demo/v1/repository/FlywaySafetyTest.java`
- `src/test/java/VitaFortis/demo/v1/repository/Rcp02MigrationTest.java`
- `src/test/java/VitaFortis/demo/v1/service/HomeSecaoServiceTest.java`
- `src/test/java/VitaFortis/demo/v1/service/PedidoPagamentoEstoqueTest.java`
- `src/test/java/VitaFortis/demo/v1/service/RecuperacaoSenhaServiceTest.java`
