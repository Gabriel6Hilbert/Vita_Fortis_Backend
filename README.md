# Vita Fortis

Aplicacao completa da Vita Fortis: API em Spring Boot e interface React compilada dentro do proprio backend. O codigo-fonte React fica em `frontend` e o build servido pelo Spring fica em `src/main/resources/static`.

## Acompanhamento do projeto

Comece pelo [painel de acompanhamento](PAINEL_ACOMPANHAMENTO.md) para ver o estado do projeto e pela [matriz de requisitos](STATUS_CONSOLIDADO_V2.md) para conferir o escopo. O [mapa do repositório](MAPA_ARQUIVOS.md) indica onde ficam os principais componentes. Para solicitar uma mudança, use o [modelo de pedido](MODELO_PEDIDO_IA.md).

Ao iniciar o Spring Boot, o site e a API ficam disponíveis no mesmo endereco:

- Site: `http://localhost:5001`
- API: `http://localhost:5001/api/v1`

## Requisitos

- Java 17
- MySQL 8
- Git

O Maven Wrapper ja esta incluido no projeto, portanto nao e necessario instalar o Maven separadamente.

## Banco de dados

Crie um usuario e banco MySQL compatíveis com as configuracoes de `src/main/resources/application.properties`, ou altere estas propriedades para os dados do seu ambiente:

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/vitafortis
spring.datasource.username=SEU_USUARIO
spring.datasource.password=SUA_SENHA
```

O parametro `createDatabaseIfNotExist=true` presente na configuracao padrao permite que o banco seja criado automaticamente quando o usuario MySQL tiver permissao.

## Como executar

No Windows (PowerShell ou Prompt de Comando):

```powershell
.\mvnw.cmd spring-boot:run
```

No Linux ou macOS:

```bash
./mvnw spring-boot:run
```

Depois, acesse `http://localhost:5001` no navegador. O React usa a API do mesmo servidor, portanto nao e necessario iniciar outro processo para o frontend.

## Testes e empacotamento

Para executar os testes:

```powershell
.\mvnw.cmd clean test
```

Para gerar o arquivo executavel:

```powershell
.\mvnw.cmd clean package
java -jar target/demo-0.0.1-SNAPSHOT.jar
```

## Desenvolvimento do frontend

```powershell
cd frontend
pnpm install
pnpm dev
```

O Vite inicia em `http://localhost:5173` e encaminha `/api` para o backend em `http://localhost:5001`.

## Atualizando o frontend incorporado

O build pronto do React fica em `src/main/resources/static`. Caso o projeto frontend seja alterado, execute:

```powershell
cd frontend
pnpm install
pnpm build
```

Em seguida, substitua o conteudo de `src/main/resources/static` pelo conteudo gerado em `frontend/dist` e valide novamente o backend.

## Checkout e integracoes

- Retirada nao cobra frete.
- Entrega exige um endereco cadastrado.
- O frete local usa `vita-fortis.checkout.frete-fixo` e `vita-fortis.checkout.prazo-padrao-dias`.
- O gateway local atende ao modo simulado. No Render de teste, `PAGBANK_SANDBOX_ENABLED` habilita o PagBank sandbox e `PAGBANK_SANDBOX_TOKEN` autentica o backend. Guarde o token nas variáveis protegidas do serviço.
- O cartão é criptografado no navegador pelo SDK oficial usando a chave pública consultada pelo backend. O pedido envia o criptograma sem persistir número ou CVV.
- O Pix mostra QR Code e copia e cola no pedido pendente. O botão de consulta atualiza o estado a partir da cobrança obtida pelo backend. Webhook automático e estorno pós-aprovação ainda são pendências.
- No frontend, use `pnpm test:catalog` para catálogo desktop e móvel e `pnpm test:three-roles-e2e` para o fluxo simulado de cliente, administração e colaborador em QA. Consulte o [guia de homologação](docs/guia-operacao-qa.md) antes de executar fluxos com gravação.
- Capturas, relatórios gerados e dumps ficam em `output/` ou `frontend/output/` localmente. Os relatórios históricos de homologação em `docs/` apontam para as capturas no histórico do Git.

## Principais APIs adicionadas

- `GET/POST/PUT/DELETE /api/v1/usuarios/{usuarioId}/enderecos`
- `GET/PUT /api/v1/me`
- `PUT /api/v1/me/senha`
- `GET /api/v1/colaborador/cashback`
- `POST /api/v1/admin/colaboradores/{id}/cashback/ajustes`
- `POST /api/v1/admin/colaboradores/{id}/cashback/baixas`
- `GET /api/v1/admin/relatorios/{tipo}.csv?inicio=AAAA-MM-DD&fim=AAAA-MM-DD`

As rotas do React sao encaminhadas para `index.html` pelo `SpaForwardController`, enquanto as rotas iniciadas por `/api` continuam atendidas pelos controllers Spring.

## Perfil de producao

O arquivo `application-prod.properties` aceita configuracao por variaveis de ambiente:

- `PORT`
- `DB_URL`
- `DB_USERNAME`
- `DB_PASSWORD`

Exemplo:

```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
$env:DB_URL = "jdbc:mysql://localhost:3306/vitafortis"
$env:DB_USERNAME = "usuario"
$env:DB_PASSWORD = "senha"
.\mvnw.cmd spring-boot:run
```

Nao ative o perfil `prod` em um banco existente sem executar o procedimento de inventario,
backup, restauracao isolada e baseline descrito em `docs/operacao/BANCO_BACKUP_FLYWAY.md`.

## E-mail transacional

Para enviar pela API HTTPS da Brevo no Render, configure as variáveis de ambiente do serviço.

- `EMAIL_TRANSPORT=brevo`
- `BREVO_API_KEY` como segredo do Render
- `EMAIL_FROM` com um remetente verificado e `EMAIL_REPLY_TO` opcional
- `FRONTEND_URL` com a URL pública da loja para os links de recuperação e pedidos
- `EMAIL_ENABLED=true` após verificar o domínio e o remetente na Brevo

Depois do deploy, solicite a recuperação de uma conta de teste e atualize um pedido de teste.
Confirme o recebimento das duas mensagens e os links para a loja.
O transporte `smtp` continua disponível com as variáveis `MAIL_*`.

Enquanto `EMAIL_ENABLED=false`, nenhum e-mail e enviado. Falhas de notificacao de pedido sao
registradas depois do commit e nao desfazem pedido, pagamento ou estoque.

## Backup e Flyway

- Procedimento seguro: `docs/operacao/BANCO_BACKUP_FLYWAY.md`.
- Backup diario: `scripts/database/backup-mysql.ps1`.
- Restauracao isolada: `scripts/database/restore-verify-mysql.ps1`.

Os scripts nunca recebem senha como argumento. Use as variaveis temporarias indicadas no runbook.
