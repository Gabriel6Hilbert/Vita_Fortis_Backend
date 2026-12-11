# Correções e validação dos três perfis — 10/12/2026

Correções dos achados do reteste do cliente, preservando as alterações preexistentes em README e FlywayRealDatabaseSafetyTest.

- Ordenação por preço usa o valor final com desconto no banco, antes da paginação, com desempate por ID.
- Inicialização HML cria somente registros ausentes. Preserva preços, estoque, kit, contas, permissões e cupom existentes. Não restaura estoque histórico já sobrescrito.
- Importadores usam projeções em lote, evitando buscas completas por SKU. O ajuste antigo de coluna MySQL só executa DDL quando metadata é incompatível. Não há nova migração.
- Favoritos removem o cartão após sucesso, mostram falha recuperável e bloqueiam cliques concorrentes. Respostas antigas não substituem a lista de outra conta.
- Estados vazios, botão de limpar filtros e avaliações têm contraste coerente com sua superfície. Layout preservado.
- Leituras HTTP compartilham o limite90s entre tentativas, em vez de até3×90s. Timeout/abort não é repetido. HTTP200 com HTML de inicialização não é interpretado como dado JSON nulo. Escritas não têm replay automático. CSRF também usa limite único90s.
- Log SQL explícito desativado no perfil homologacao, como já ocorria em prod.
- Ajuste após smoke público: conclusão de favorito notifica a lista que foi aberta durante a gravação, vinculando evento/versão à conta. Leitura antiga e evento de outra conta não sobrescrevem a seleção. Caminho do detalhe também notifica. Dez regressões novas em390/1440 aprovadas, além da compatibilidade nas quatro larguras.
- Atalho flutuante WhatsApp fica restrito à loja pública e não cobre controles de ADMIN/COLABORADOR.
- Fechamento da troca de perfil: login aguarda confirmação do logout anterior. Saída não confirmada bloqueia novo POSTlogin, inclusive após recarga; tentativa seguinte permite confirmar saída e recuperar. Proteção de versão impede leitura antiga restaurar outro usuário. Oito casos390/1440 e regressão de sessão aprovados, além de lint/build. Sem mudança de senha ou nova regra de autorização.

## Evidências locais

- Maven155 testes, zero falhas/erros, quatro ignorados por dependências de banco isolado/clone.151 executados.
- Reexecução dos initializers:20 statements, zero inserts/updates/deletes em banco já preparado. Sem MySQL real nesta etapa.
- Lint/build e regressões de catálogo, resiliência, sessão e pagamento/SAC simulado aprovados.
- Contraste e favoritos exercitados em390,360,430 e1440px, com erro, recuperação, recarga e cliques repetidos.
- React/Vite e Spring/H2 integrados: cliente criou pedido novo local#1, administrador aprovou, colaborador recebeu crédito. E-mails e PagBank desabilitados explicitamente no processo local. Esse resultado não prova sandbox público.
- Harness integrado teve primeira tentativa antes da prontidão do servidor e depois um seletor antigo incompatível com a apresentação do cupom. Falhas preservadas; execução final passou após prontidão e ajuste do seletor, sem alterar funcionalidade para o teste.

## Publicação e limites

Deploy autorizado pelo usuário. Auto-deploy do serviço vita-fortis-loja está desligado. Publicar esta revisão manualmente e verificar SHA, hashes JS/CSS, interface, APIs e perfis no mesmo candidato. Registro detalhado desta execução em output/correcoes-release-2026-12-10 na máquina de trabalho.

Antes da publicação, API pública confirmou login, sessão, autorização e logout de CLIENTE, COLABORADOR e ADMIN. Catálogo público188 e administrativo234 foram registrados para comparação posterior de preço, estoque e ativação.

A demora inicial observada correspondeu a startup174,701s no serviço Free. Após aquecimento, versão e catálogo responderam em frações de segundo a poucos segundos nas amostras. Reduzir consultas não elimina a suspensão após inatividade do plano. Medir novamente após o deploy. Não foi alterado plano/custo.

Mantida a proibição de mensagens externas. Não confirmar pagamentos/pedidos no Render, não alterar senha automaticamente e não cancelar/reembolsar pedidos anteriores, incluindo#41/#42. Pix real, conciliação independente, webhook duplicado e pós-venda financeiro exigem evidência própria. Teste local ou implantação Live não os aprova. Conteúdo comercial de teste permanece dependente de decisão do proprietário.
