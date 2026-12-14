# Publicação das otimizações de consultas — 14/12/2026

Publicação solicitada explicitamente pelo usuário no serviço Render existente `vita-fortis-loja`, branch main. Manter o plano Free, configuração, segredos e dados comerciais. Base: `dd0e31c`; identificar o SHA funcional final no registro de publicação.

Escopo: carrinho sem releituras de subtotal/recálculos duplicados; listagem de pedidos com relações em lotes; métricas com projeções e soma do período anterior no banco; desempate por ID nos filtros de nome/mais vendidos. Contratos e validações de segurança/estoque/pagamento preservados. Não há nova migração ou mudança de índice, pool, timeout ou frontend.

Validação antes da preparação: hashes dos 11 arquivos de código/testes idênticos ao conjunto validado em `output/otimizacao-consultas-2026-12-14/resultado-final.json`. Suíte final com 174 testes totais, 158 executados, zero falhas/erros, 16 opcionais ignorados. Seis testes MySQL de consultas, quatro unitários de relatórios e nove testes MySQL de pagamento passaram nas execuções registradas. Não repetir a suíte sem mudança relevante não transforma teste local em prova de publicação.

O Dockerfile compila o React e copia frontend/dist para o pacote Spring. Conferir o SHA público e os hashes JS/CSS após o deploy, junto dos testes de API e interface. Não editar manualmente assets históricos no checkout.

Verificação pública preparada: login/logout e permissões dos três perfis; carrinho da conta de teste e isolamento; pedidos e histórico; métricas comparadas aos pedidos/produtos consultados na API; catálogo, filtros combinados e páginas responsivas. Consulta de carrinho pode executar a reconciliação normal dos itens da conta de teste. Não criar pedidos/cobranças nem alterar preços/estoque/perfis ou enviar mensagens.

Comparar antes/depois catálogo, pedidos e indicadores estáveis. Registrar alteração concorrente se houver, em vez de considerar qualquer diferença automaticamente regressão. Não há acesso de instrumentação SQL do MySQL publicado; contadores 28→16, 182→5, 301→6 e 126→5 continuam sendo evidência do MySQL isolado.

Não foi solicitado novo teste de cartão/Pix oficial, webhook, estorno ou envio de e-mail. Esses resultados permanecem pendentes de validação específica. A credencial local anteriormente disponível para backup externo foi recusada; esta release não modifica o schema. Não executar backup/repair/migrate externo manualmente para publicar essas consultas.

Preparação e limites: [entrega técnica](ENTREGA_OTIMIZACAO_CONSULTAS_2026-12-14.md), [guia de hospedagem futura](GUIA_HOSPEDAGEM_CUSTOS_OPERACAO_2026-12-14.md) e [plano de produção](PLANO_PRODUCAO_E_CONSULTAS_2026-12-14.md). Esses documentos incluem estados históricos anteriores à publicação desta release.

Evidências desta publicação: `output/deploy-consultas-2026-12-14/`. Somente status Live mais verificação do workload permite declarar publicação concluída; um disparo aceito não é conclusão. Preservar alterações preexistentes de README e FlywayRealDatabaseSafetyTest fora do commit funcional.
