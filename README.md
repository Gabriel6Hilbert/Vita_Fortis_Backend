# Vita Fortis

E-commerce em React e Spring Boot com MySQL. [Loja de homologação no Render](https://vita-fortis-loja.onrender.com/)

## Entrega de 05/12/2026

**Posição em 03/12.** O Render serve o commit funcional `d47ccc9`. A meta é concluir o aceite da homologação em **05/12**, após as verificações abaixo.

| Área | Já está pronto |
| --- | --- |
| Loja e perfis | Catálogo desktop e móvel, sacola, login e acesso de cliente, administrador e colaborador verificados. |
| Cartão PagBank | Checkout embutido validado no sandbox. Pedido **#33** recusado, sem baixa de estoque ou cashback. Pedido **#34** aprovado, com baixa de 1 unidade e R$ 7,50 creditados ao colaborador vinculado ao `COLAB10`. |
| E-mail Brevo | API HTTPS ativa no Render. Recuperação e notificações de pedido entregues. O link de recuperação abriu o formulário da loja. |
| Banco e testes | Flyway validou oito migrações no MySQL 8.4 do Render. Suíte local com 111 testes, nenhum erro ou falha e quatro ignorados. Lint e build do frontend passaram. |

| Falta | Previsão |
| --- | --- |
| **Recuperação de senha** — trocar a senha pelo link e entrar na loja com a nova senha. | 04/12, conforme disponibilidade para o teste manual. |
| **Pix sandbox** — validar QR Code, pagamento e confirmação do pedido na loja. | 04/12, conforme disponibilidade para o teste manual. |
| **PagBank** — localizar no sandbox a tentativa anterior ao ajuste do HTTP 500. Webhook autenticado e devolução pelo provedor continuam pendentes. | Revisar em 05/12 e registrar o que ficar fora do fechamento. |
| **Carrinho e aceite** — repetir o fluxo de compra e observar o bloqueio de banco registrado anteriormente. Nove consultas concorrentes posteriores retornaram HTTP 200. | 05/12, junto da validação final. |

## Central de Atendimento — implementação local de 06/12/2026

A rota `/central-de-atendimento` reúne 16 motivos em seis categorias, FAQ expansível, revisão de mensagem para WhatsApp e canais telefônico/e-mail. Menu, rodapé, conta, detalhes e confirmação do pedido levam à central. A consulta de compras usa a sessão e retorna somente o resumo dos pedidos do cliente.

O painel administrativo oferece a aba Atendimento para configurar contatos, dias/horários, mensagem e ativação dos canais. A migração aditiva V8 cria `configuracao_atendimento`. Antes do primeiro salvamento, o telefone vem de `vitafortis.loja.telefone` e o e-mail principal de `vitafortis.atendimento.email`, com fallback para `vitafortis.loja.email`. Os contatos definidos pela empresa são atendimento@vitafortis.com.br para suporte e lojavitafortis@gmail.com como contato adicional. O menu superior e a central oferecem acesso ao índice de todas as políticas em `/politicas`. O horário fica vazio até ser informado pela empresa.

Implementação aplicada sobre a branch main atualizada em 501f85c. Suíte Maven com 114 testes, zero falhas, zero erros e quatro ignorados. Validação local inclui lint/build, testes de interface com API simulada em 1440/390 px, catálogo, resiliência, permissões e isolamento de pedidos no Spring. A implantação deverá aplicar V8 no banco alvo e incluir o bundle React gerado pelo processo habitual. Conferir contatos oficiais e horário no painel antes do uso público. Ligações e envio efetivo no WhatsApp dependem da verificação operacional dos canais.

## Rodar e validar

Java 17 e MySQL 8. Configure o banco com `DB_URL`, `DB_USERNAME` e `DB_PASSWORD`. Consulte [`.env.example`](.env.example) para os demais parâmetros.

```powershell
.\mvnw.cmd spring-boot:run
.\mvnw.cmd test
```

A aplicação serve loja e API em `http://localhost:5001`. Para trabalhar no frontend, entre em `frontend` e rode `pnpm install` e `pnpm dev`. Verifique com `pnpm lint`, `pnpm build` e `pnpm test:catalog`. Testes de compra gravam pedidos e devem usar dados de homologação.

- **Código** — fonte React em `frontend/src`, backend em `src/main/java`, testes em `src/test` e migrações em `src/main/resources/db/migration`.
- **Configuração** — `Dockerfile` e `render.yaml` para o deploy. PagBank usa `PAGBANK_SANDBOX_ENABLED` e `PAGBANK_SANDBOX_TOKEN`. Brevo usa `EMAIL_ENABLED`, `EMAIL_TRANSPORT=brevo`, `BREVO_API_KEY`, `EMAIL_FROM` e `FRONTEND_URL`. Cadastre as credenciais como segredos do serviço.
- **Banco** — valide backup e restauração em MySQL isolado antes de migrar dados reais. Os utilitários ficam em `scripts/database`. Migrações aplicadas devem ser preservadas.
- **Histórico** — [relatórios, PDFs, capturas, requisitos, pacote jurídico e procedimentos anteriores](https://github.com/Gabriel6Hilbert/Vita_Fortis_Backend/tree/d47ccc9408d115b73add26e446f6be6f00955b54).
