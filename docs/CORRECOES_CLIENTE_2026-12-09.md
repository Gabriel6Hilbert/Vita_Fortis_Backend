# Correções locais da jornada do cliente — 09/12/2026

As correções foram implementadas sobre a revisão auditada, preservando as alterações preexistentes de `README.md` e `FlywayRealDatabaseSafetyTest.java`. Não houve commit, push, deploy, migração externa, alteração de preços/catálogo/políticas nem mensagens externas.

## Entrega e rastreabilidade

- [Relatório atualizado, causas, arquivos, evidências e pendências](../output/auditoria-cliente-2026-12-09/correcoes/relatorio.html).
- [Matriz dos 150 cenários](../output/auditoria-cliente-2026-12-09/correcoes/matriz-testes.csv): conserva status/evidência originais e acrescenta revalidação local. Os 24 bloqueados têm dependências explícitas; os sete não aplicáveis foram preservados.
- [Dados estruturados](../output/auditoria-cliente-2026-12-09/correcoes/auditoria.json) e [checks executados](../output/auditoria-cliente-2026-12-09/correcoes/validacao.json).

## Alterado

Sacola anônima limitada ao estoque; transferência com itens preservados, erro visível, correção e alvo idempotente; concorrência serializada e recuperação de conflito. Endereço e telefone têm validação no frontend/backend, inclusive revalidação de endereço antigo no checkout. CEP consultado na submissão impede o desvio pelo Enter; consulta indisponível exige confirmação manual explícita. O backend rejeita formato/repetição de CEP, sem certificar a existência postal de toda sequência numérica.

Cupom pode ser removido e recalcula totais/cashback; código vazio não faz HTTP. Login inválido retorna 401 com mensagem genérica, mantendo 403 para falta de permissão. SAC aceita gramagens e referências legítimas e mantém bloqueios contextuais de segredos/documentos. Contraste, nomes/foco de controles, disponibilidade e alternativa de objetivos vazios foram corrigidos. WhatsApp não sobrepõe o checkout; visitante recebe orientação de login. Taxonomia foi corrigida na apresentação, sem alterar vínculos comerciais.

Pix: intenção persistida em transação anterior à chamada; chave única, assinatura da revisão e comprador original; tentativa inconclusiva bloqueia nova cobrança; recuperação preserva sacola modificada; repetições usam a mesma chave. Reenvios sem referência ficam limitados a 15 minutos, seguindo para conferência operacional após esse intervalo, sem supor idempotência remota eterna. Erros registram somente código/status/correlação sanitizados; timeout/5xx/rate limit/erros desconhecidos não viram recusa definitiva. QR, copia e cola e vencimento persistem. A conciliação consulta pagamentos aprovados e só classifica estorno integral após confirmação do valor pelo provedor, sem solicitar estorno. Mercadorias já enviadas ou entregues não são repostas ao estoque por uma confirmação exclusivamente financeira.

## Testado

Lint e build aprovados. Suíte Maven completa: 149 testes, zero falhas/erros, quatro ignorados por dependerem de banco externo/configuração explícita. Regressores de pagamento, migração e concorrência têm logs próprios em `correcoes/`; os resultados finais e limites constam em `validacao.json`.

Interface React/Spring/H2 real: 11 grupos, 13 capturas, 218 respostas com rotas/status sanitizados, jornada principal em 390 px e passagens em 360/430/1440. Estoque, transferência rejeitada e recuperada, cliques rápidos, cupons, perfil/protocolo, validações, modal, catálogo, objetivos e SAC foram exercitados. Offline real produziu erro e recuperação. CEP Enter e apresentação de Pix foram testados separadamente com fixtures de API, sem apresentá-las como aceite do PagBank.

Os papéis executados foram backend e frontend em subagentes, com consolidação, Pix e revisão pelo agente principal. Nenhum teste utilizou pedido externo anterior.

## Não testado / pendente

O usuário adiou a configuração/acesso do token sandbox. Portanto, a resposta real do Pix, a causa definitiva das duas tentativas antigas, QR real, pagamento, vencimento, conciliação independente e ausência de duplicidade remota permanecem pendentes. As fixtures não os aprovam. Webhook autenticado não existe no projeto e segue bloqueado por contrato/autenticação/eventos controlados. Pós-venda operacional depende de registro no canal e equipe; prévia não é solicitação, solicitação não é aprovação, aprovação não é estorno confirmado.

Texto de edição, marca de teste, consolidação de categorias, retirada/horários e aprovação jurídica continuam decisões do proprietário. Não houve curadoria inventada. Nova senha real permanece manual; fixtures de testes da política de senha não substituem essa etapa. Sem aparelho físico, teclado virtual real ou leitor de tela.

## Migração e publicação

`V12__tentativa_pagamento_recuperavel.sql` é aditiva: chave idempotente única, referência Order, vencimento e snapshot/assinatura da tentativa. Foi ensaiada em H2 isolado, preservando registros/totais e impedindo chave duplicada; MySQL não foi validado nesta rodada. Nenhuma migração externa foi aplicada. Em eventual reversão de código, manter as colunas adicionais; não há necessidade de exclusão destrutiva.

O build está em `frontend/dist`; bundles históricos de `src/main/resources/static/assets` foram preservados. Não há publicação desta correção nem declaração de produção pronta.

## Dados de teste remanescentes

As contas locais 5–9, endereços, sacolas e protocolos existiram somente no H2 em memória; o servidor desta tarefa foi encerrado e os dados descartados. A rodada integrada concluída usou a conta 9, produtos 217/218 com duas unidades cada, um endereço, protocolo local `RCP-20261209200823-B91B3877` e zero pedidos. Bancos dos testes Java também foram descartados ao encerrar os processos. Permanecem somente fontes e artefatos de evidência. Uma captura inicial de tentativa está também em `C:/Users/Usuário/Desktop/vita_fortis/output/auditoria-cliente-2026-12-09/correcoes/integrado`; os resultados finais ficam dentro do repositório.

Os dados da auditoria pública original permanecem intactos: contas Alfa/Beta, pedidos #41/#42, avaliação e protocolo descritos no relatório original. Nenhum pedido anterior foi cancelado, reembolsado ou modificado. Não houve solicitação/aprovação/confirmação de estorno externo nesta rodada.
