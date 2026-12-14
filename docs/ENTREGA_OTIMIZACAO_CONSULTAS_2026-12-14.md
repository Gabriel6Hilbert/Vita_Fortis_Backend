# Otimização de carrinho, pedidos, painel e filtros — 14/12/2026

Solicitação: medir e otimizar as consultas do backend, priorizando carrinho/pedidos/painel e depois busca/filtros, além de detalhar custos e operação da hospedagem futura. Base do código: `dd0e31c` + alterações locais identificadas. Nenhuma alteração comercial externa ou publicação faz parte desta entrega.

## Alterado

- Carrinho: subtotal calculado sobre a coleção gerenciada, que já reflete itens adicionados/removidos e preços reconciliados. Eliminados recálculo/gravação duplicados antes de formar a resposta. Mantidos autorização, ordem de locks, refresh dos produtos, revisão de preço, cupom e versionamento.
- Pedidos: relações de usuário/cupom/colaborador carregadas junto da listagem; itens e histórico carregados em lotes. Produtos referenciados também podem ser carregados em lote. Contratos, conteúdo dos itens/histórico e filtro por proprietário preservados.
- Painel: consultas específicas trazem somente campos usados nas métricas. Aprovados e intervalo são filtrados no banco; faturamento anterior usa SUM. Estoque baixo usa projeção filtrada/ordenada no banco. Fórmulas e DTO público mantidos.
- Busca/filtros: a consulta combinada já fazia dois SQLs; mantidos os filtros existentes sem novo índice ou cache. Ordenações por nome/mais vendidos agora desempatam por ID, estabilizando a paginação de nomes/vendas iguais. Ordenação por preço final continua antes da paginação.

## Comparação executada em MySQL

MySQL nativo 8.0.44 descartável em loopback:33427/audit_queries, Java 17, Spring e dados sintéticos. Sem banco externo. Mesmo cenário lógico antes/depois: 130 pedidos (120 no período atual), dois itens/histórico por pedido, dois compradores, 40 produtos adicionais e carrinho com 12 itens. E-mail e provedor desligados. Três amostras por fase/cenário; primeira separada, intervalos abaixo usam somente duas aquecidas. Não se calcula p95 nem capacidade de usuários com esse número de amostras.

| Consulta | SQL antes | SQL depois | Entidades antes → depois | Tempo aquecido local antes → depois |
|---|---:|---:|---:|---|
| Carrinho, 12 itens | 28 | 16 | 38 → 38 | 34,56–56,50 → 30,41–33,77 ms |
| Pedidos do cliente, 70 pedidos | 182 | 5 | 321 → 321 | 197,27–235,89 → 29,18–45,89 ms |
| Listagem admin, 130 pedidos | 301 | 6 | 560 → 562 | 281,07–334,33 → 35,76–44,69 ms |
| Métricas, 120 pedidos no período | 126 | 5 | 522 → 1 | 139,27–153,58 → 19,48–22,74 ms |
| Busca/filtros combinados | 2 | 2 | 7 → 7 | 17,07–17,14 → 18,76–20,26 ms |

O ganho principal de pedidos é reduzir idas ao banco; não se reduziu o conteúdo retornado por esses endpoints. O painel deixou de materializar entidades comerciais completas. Busca/filtros não demonstraram um problema de quantidade de SQL nessa fixture; o intervalo de tempo não é evidência suficiente para atribuir ganho relevante nesse caminho. Nenhuma latência de produção foi inferida destes tempos locais.

## Testado e rastreabilidade

`ConsultasLojaPerformanceTest` registra as amostras e verifica fórmulas financeiras do painel, período anterior/vazio, permissões de cliente/colaborador, itens/histórico dos pedidos, isolamento de proprietário, filtros combinados, total/páginas/preço final, reprecificação, remoção de item e paginação com empates. Os limites de SQL/entidades são verificados na fase after.

Linha de base: cinco testes, zero falhas/erros/ignorados. Primeira rodada depois: 15 testes direcionados, zero falhas/erros/ignorados. Após essa rodada, o teste foi ampliado com permissão do colaborador, limites adicionais de SQL e empates na paginação; fonte funcional permaneceu a mesma. O reteste final direcionado executou seis testes MySQL e quatro unitários de relatórios, todos aprovados. Os tempos da tabela são dessa medição final.

A primeira suíte completa executou 174 testes, com uma falha no teste unitário de métricas que ainda simulava a consulta antiga. Seus nove testes MySQL de pagamento passaram. A fixture desse teste unitário foi atualizada para as projeções/consultas aprovadas no banco, mantendo as verificações de valor, estoque baixo e intervalos; nenhuma fonte funcional mudou para resolver essa falha. A execução foi preservada em full-tests.log. Resultado da suíte completa final deve ser consultado no registro de execução e nos logs, sem presumir aprovação a partir de uma execução parcial.

Registro final executado:

- `mvnw.cmd -Dtest=RelatoriosFiltrosTest,ConsultasLojaPerformanceTest -Dqueries.mysql=true -Dqueries.phase=after test`: dez testes aprovados (seis MySQL e quatro unitários), zero falhas/erros/ignorados; `final-targeted.log`.
- `mvnw.cmd test`: 174 totais, 158 executados, zero falhas/erros e 16 opcionais ignorados; `full-final.log`, encerrado às 09:50:28 (America/Sao_Paulo).
- Nove testes de pagamento MySQL aprovados na execução com `-Dcharge.phase=after`; a única falha dessa execução era a fixture unitária corrigida acima. Resultados controlados de conexão/locks em `payment-after.json`; não houve mudança funcional depois dessa prova.
- `git diff --check` e conferência de whitespace dos arquivos novos aprovados. Nenhuma suíte React repetida, pois não houve alteração frontend.

Rastreabilidade desta solicitação: carrinho → CarrinhoService/ConsultasLojaPerformanceTest/CarrinhoControllerIntegrationTest; pedidos/filtros → PedidoRepository/Pedido/Produto/PedidoFiltrosIntegrationTest; painel → MetricasService/projeções de métricas/testes de fórmulas e permissões; catálogo → FiltroProduto/CatalogoFiltrosPaginacaoIntegrationTest/ReleaseCatalogoRegressionIntegrationTest. Preservados os resultados históricos da matriz de cliente; esta medição técnica não reclassifica cenários externos ou financeiro/jurídico como aprovados.

## Limites e pendências

- Listagens de pedidos continuam retornando o histórico completo conforme o contrato atual. O carregamento em lotes reduz consultas, mas histórico muito grande ainda exige paginação de API/frontend em trabalho próprio.
- O painel ainda recebe projeções de pedidos/itens do período para montar as séries e os rankings. Volume muito grande pode exigir agregação SQL adicional; não foi alegada capacidade ilimitada.
- Locks de produtos no carrinho são necessários à consistência e continuam existindo; não foram removidos para melhorar um número de benchmark.
- Sem teste de carga/saturação, MySQL 8.4 do destino ou medição pública desta fonte. A suíte usa H2 e os ensaios direcionados MySQL 8.0.44; antes da migração, repetir no MySQL 8.4 equivalente ao destino.
- PagBank nos testes é controlado, sem provar cobrança/Pix/webhook oficial. Nenhum pedido, preço, estoque ou mensagem externa foi alterado.
- Sem nova migração, alteração de índice, pool ou timeout. Sem alteração frontend; lint/build React não foram repetidos.

## Arquivos e evidências

Fontes: CarrinhoService, MetricasService, PedidoRepository, ProdutoRepository, Pedido, Produto, FiltroProduto e novos MetricaPedidoDto/MetricaItemDto. Teste novo: ConsultasLojaPerformanceTest; fixture atualizada: RelatoriosFiltrosTest. Documentos: este arquivo, guia de hospedagem e seção local no README após validação. Alterações preexistentes de README, FlywayRealDatabaseSafetyTest e plano de produção preservadas.

Evidências locais: `output/otimizacao-consultas-2026-12-14/before.json`, `after.json`, `comparacao.json`, `comparacao.csv`, logs de testes e script comparar.mjs. O arquivo de medição histórico do pagamento é preservado e restaurado após a suíte.

Consolidação e hashes das fontes em `resultado-final.json`. Os schemas audit_queries, audit_charge e audit_charge_migration criados nesta execução foram removidos e a instância MySQL descartável da porta 33427 foi encerrada. A evidência histórica de pagamento foi conferida byte a byte após restauração.

Hospedagem detalhada em [GUIA_HOSPEDAGEM_CUSTOS_OPERACAO_2026-12-14.md](GUIA_HOSPEDAGEM_CUSTOS_OPERACAO_2026-12-14.md); roteiro de migração em [PLANO_PRODUCAO_E_CONSULTAS_2026-12-14.md](PLANO_PRODUCAO_E_CONSULTAS_2026-12-14.md).

Publicação: não feita. Sem commit, push, contratação, mudança de plano, DNS ou deploy nesta execução. O serviço publicado continua na revisão anterior.
