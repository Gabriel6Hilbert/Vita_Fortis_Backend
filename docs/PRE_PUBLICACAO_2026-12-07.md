# Pré-publicação da main — 07/12/2026

Publicação autorizada pelo proprietário após a entrega local. Alvo confirmado pelo plugin Render: serviço `vita-fortis-loja`, ID `srv-dbqqgv6c6qcc73848slg`, repositório `Gabriel6Hilbert/Vita_Fortis_Backend`, branch `main`, deploy automático desativado. A alternativa permanece intacta.

Validações da implementação estão em [ENTREGA_AJUSTES_2026-12-07.md](ENTREGA_AJUSTES_2026-12-07.md). Além delas:

- Dois testes MySQL direcionados passaram para bancos novos e tabela de atendimento preexistente.
- O backup integral de hoje, anterior ao reparo da V8, foi restaurado no MySQL local `127.0.0.1:33406`, banco descartável `vitafortis_restore_release_20261207`.
- Somente o histórico do clone descartável foi reparado para remover a tentativa falha da V8 presente naquele backup. Aplicadas V8–V11 e validada a versão final 11. Segunda execução sem novas migrações.
- Comparação antes/depois preservou os 234 produtos, seus preços/descontos/estoque, os 36 pedidos com totais/status e os hashes de senha existentes.
- A credencial local não permitiu gerar um novo backup do banco externo. O ensaio utilizou a cópia integral já validada de hoje; nenhuma restauração foi executada no banco externo. Essa cópia não deve ser restaurada sobre dados mais recentes.
- Evidências: `output/deploy-main-2026-12-07/migracoes-mysql.log` e `clone-v11.log`.

O Dockerfile recompila o React e copia o resultado para o Spring durante o build. Os bundles históricos do repositório não foram editados manualmente.

Este documento registra a preparação. Deploy concluído exige confirmação de status Live, SHA público e smoke test do mesmo commit. Pagamento real, envio de mensagens e aceite final do Pix permanecem fora deste ensaio.
