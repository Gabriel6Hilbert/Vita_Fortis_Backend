# Plano de consultas, deploy e operação em produção

Data: 14/12/2026. Estado: proposta para execução; nenhuma contratação, migração ou publicação autorizada por este documento. A avaliação de upgrade do Render foi encerrada sem salvar alteração de plano.

## Decisão recomendada

Concentrar o trabalho atual nas consultas e na jornada de compra. Para o lançamento, manter a aplicação React/Spring em Docker, com MySQL separado e próximo da aplicação. Priorizar São Paulo se o público continuar majoritariamente brasileiro. Confirmar orçamento, disponibilidade, versão do MySQL e latência real antes da contratação.

Minha primeira opção para esse cenário é AWS Lightsail em São Paulo, com banco gerenciado. DigitalOcean é a alternativa de operação simples nos EUA. Hetzner entra na comparação quando a prioridade é custo e há responsável por administrar servidor e banco. A escolha final depende do orçamento e da responsabilidade pela operação.

## 1. Consultas do backend: prioridades práticas

Base: commit publicado `dd0e31cee6d3ac54671b3849fbb479fdf62f8dac`. Evidência atual em `output/reteste-consultas-2026-12-14/resultado.json` e `relatorio.md`: 16 testes direcionados, 18 cenários de interface e 60 leituras repetidas públicas aprovados. Os contadores SQL abaixo foram medidos no MySQL local isolado; não são instrumentação do banco publicado.

| Área | Evidência atual | Próximo trabalho | Critério de aceite |
|---|---|---|---|
| Login | Uma consulta de autenticação, sem buscar o usuário novamente para formar a resposta | Medir separadamente senha, SQL e HTTP; conservar o custo seguro do hash | Login correto/incorreto e logout funcionam; nenhuma leitura duplicada sem necessidade |
| Sessão `/me` | Duas consultas: estado da conta e dados atuais; uma entidade carregada | Revisar chamadas simultâneas de sessão pelo frontend antes de pensar em cache | Desativação e mudança de perfil continuam revogando acesso imediatamente |
| Catálogo | Duas consultas em páginas de 12 e 100 itens | Medir busca, categoria, marca, objetivo e ordenação por preço com volume representativo | Paginação e ordenação corretas; SQL não cresce uma vez por produto |
| Favoritos | Sete SQLs para 12 favoritos, contra 63 na medição histórica | Medir 0/12/50 favoritos, DTO e tamanho da resposta; avaliar projeção de cartão se coleções continuarem caras | Contrato e imagens preservados; erro, mutação, navegação e troca de conta corretos |
| Edição de produto | Sete SQLs totais e duas entidades carregadas; a validação de código não carrega o catálogo inteiro | Verificar plano da busca de código e normalização no banco | Código próprio permitido; duplicidade case-insensitive rejeitada no cadastro/edição |
| Carrinho | Fluxo tem reconciliação de preços e locks que ainda precisam de medição por operação | Medir GET, adicionar, quantidade, cupom e revisão, com carrinhos pequenos/grandes | Preço calculado no backend; estoque e totais consistentes; transações curtas |
| Pedidos/painel | Há consultas de listagem e agregações a avaliar com histórico maior | Medir lista/detalhe por perfil, totais e volume; revisar paginação onde a resposta for ilimitada | Dados somente do proprietário; painel não carrega todo o histórico para calcular resumo |
| Pagamento | Espera pelo provedor sem transação ativa/locks nos testes controlados; concorrência preservada | Repetir timeout/retomada e conciliação no provedor oficial | Uma cobrança lógica, uma baixa de estoque; resposta antiga não regride pagamento |

Ordem de execução: (1) carrinho/pedidos/painel; (2) busca e filtros de produtos; (3) favoritos com volume; (4) revisão das chamadas repetidas de sessão. Login e pagamento mantêm suas regressões obrigatórias.

Para cada alteração: capturar SQLs, linhas examinadas, entidades, tempo da consulta e tempo HTTP; separar primeira chamada das seguintes; executar EXPLAIN em banco isolado equivalente ao destino. Só propor índice depois dessa evidência. `upper(codigo)` e `lower(nome)` não comprovam uso eficiente do índice apenas por existir um índice simples. Não elevar pool, timeout ou cache como substituto do diagnóstico.

Teste de carga proposto: ambiente isolado com dataset sanitizado e tamanhos explícitos, etapas de 10/25/50 usuários simultâneos por cinco minutos, começando com leituras; escrita e pagamento com fixtures separadas. Medir p50/p95, erros, espera por conexão, CPU/RAM e locks. Os números são roteiro inicial, não capacidade já comprovada nem expectativa de tráfego. Interromper ao haver saturação, erro ou risco de custo. Carga não será disparada no ambiente comercial atual.

## 2. Hospedagens comparadas

Valores de lista consultados em 14/12/2026, em dólares, sem impostos/câmbio/excedentes. São estimativas de componentes, não orçamento final nem capacidade garantida.

| Opção | Implantação sugerida | Referência de custo | Trade-off |
|---|---|---|---|
| AWS Lightsail, São Paulo | VM Linux de 4 GB/2 vCPU + MySQL gerenciado separado | VM US$ 24/mês + banco criptografado de 2 GB US$ 30/mês = US$ 54/mês de base | Minha preferência para público brasileiro; requer administrar SO/Docker e validar compatibilidade do banco |
| DigitalOcean, Nova York | Droplet de 4 GB/2 vCPU + Managed MySQL | US$ 24/mês + MySQL a partir de US$ 15,15/mês = a partir de US$ 39,15/mês | Alternativa simples; região fora do Brasil, medir latência; banco de entrada precisa de validação de capacidade |
| Hetzner, Ashburn | VPS + MySQL em host separado/rede privada | Cotar CPU/RAM, segundo servidor, IPv4 e backup no painel antes de comparar o total | Avaliar como alternativa de custo; mais administração própria; regiões oficiais não incluem Brasil |

Fontes: [AWS preços](https://aws.amazon.com/lightsail/pricing/), [regiões Lightsail](https://docs.aws.amazon.com/lightsail/latest/userguide/understanding-regions-and-availability-zones-in-amazon-lightsail.html), [lançamento dos serviços em São Paulo](https://aws.amazon.com/about-aws/whats-new/2026/06/amazon-lightsail-aws-regions/), [Droplets](https://www.digitalocean.com/pricing/droplets), [MySQL gerenciado DigitalOcean](https://www.digitalocean.com/pricing/managed-databases), [regiões DigitalOcean](https://docs.digitalocean.com/platform/regional-availability/), [regiões Hetzner](https://docs.hetzner.com/cloud/general/locations/).

Na AWS, a tabela distingue o banco de entrada sem criptografia em repouso do plano criptografado; o orçamento acima usa o criptografado. Confirmar preço/disponibilidade regional no console. Na DigitalOcean, confirmar a versão/edição e requisitos de HA: plano de entrada de um nó não significa alta disponibilidade. Há mudanças recentes nas opções de standby da edição Standard: [política atual MySQL](https://docs.digitalocean.com/products/databases/mysql/). Backups do servidor, armazenamento de mídia, domínio, observabilidade e tráfego excedente ficam fora das bases da tabela.

Compatibilidade obrigatória: o banco externo atual foi identificado como MySQL 8.4 nos logs desta sessão. A [documentação de escolha de banco Lightsail](https://docs.aws.amazon.com/lightsail/latest/userguide/amazon-lightsail-choosing-a-database.html) ainda lista 8.0; não ficou comprovada a oferta 8.4 na região apenas por essa página. Confirmar os blueprints disponíveis na API/console antes de aprovar a combinação. Se não houver MySQL 8.4 compatível, cotar RDS na mesma região ou escolher outro destino; a base de US$ 54 deixa de ser orçamento aplicável nessa alternativa. Não planejar downgrade do banco comercial. A documentação DigitalOcean confirma MySQL 8.4, mas resta ensaiar restauração com a versão minor, collation, SQL mode e permissões do destino.

Primeira instalação: uma VM de aplicação pode ser suficiente se o teste de carga confirmar. Isso mantém um ponto único de falha da aplicação e exige aceitar interrupções/manutenção. Uma meta de disponibilidade mais alta exige duas instâncias e balanceador, banco com failover e tratamento de sessões compartilhadas — orçamento separado. Não há necessidade demonstrada de Kubernetes nesta fase.

## 3. Arquitetura inicial

```mermaid
flowchart LR
    U[Cliente] --> E[Domínio e HTTPS]
    E --> P[Proxy reverso]
    P --> A[Docker: React e Spring]
    A --> D[MySQL separado na mesma região]
    A --> G[Gateway de pagamento]
    A --> M[Provedor de e-mail]
    D --> B[Backups e recuperação]
```

- Manter React e API na mesma origem no lançamento, aproveitando o pacote atual e evitando uma mudança simultânea em CORS/cookies.
- Aplicação e banco na mesma região e, quando suportado, rede privada. TLS validado na conexão com o banco; porta MySQL sem exposição pública irrestrita.
- Proxy termina HTTPS e encaminha a origem corretamente. Cookies seguros, HttpOnly, SameSite e CSRF permanecem ativos.
- CDN opcional para arquivos estáticos versionados. Não colocar sessão, carrinho, pedidos, admin ou respostas personalizadas em cache compartilhado.
- Na primeira migração, preservar imagens/vídeos já persistidos no banco e inventariar qualquer arquivo legado em uploads. Mover mídia para object storage é mudança posterior, se volume/tráfego justificar.
- Começar com o pool Hikari atual de dez conexões e ajustar por medição/limite do banco. Somar pools de todas as instâncias e reservar conexões para migração/operação.
- Começar com uma instância de aplicação; hoje sessões dependem do processo. Reinício pode exigir novo login. Antes de escalar horizontalmente, validar sessão compartilhada e invalidação correta.

## 4. Preparação do código antes do lançamento

Achados de fonte desta avaliação:

1. O Dockerfile já compila o React, empacota Spring e executa com usuário sem privilégios. Reaproveitar e publicar imagem identificada pelo SHA do commit; validar no pipeline e promover a mesma imagem.
2. `application-prod.properties` já exige MySQL externo, `ddl-auto=validate`, cookies seguros e Flyway com clean desabilitado. Exigir `SPRING_PROFILES_ACTIVE=prod`; não depender dos padrões do perfil base, que usa `ddl-auto=update` e Flyway desligado.
3. `HomologacaoDataInitializer` está limitado a homologação. Revisar contas/produtos/cupons já existentes antes de lançar, com decisão do proprietário sobre dados comerciais.
4. `CatalogoFtwDataInitializer` roda como CommandLineRunner sem condição de perfil/property nessa classe. Os importadores e o inicializador de compatibilidade de schema precisam virar ações explícitas ou ter guardas para produção. Apenas definir uma flag não comprova que todos deixarão de executar. Preservar o catálogo existente; testar boot sem importações ou DDL fora do Flyway.
5. `PagBankSandboxClient` aponta para `sandbox.api.pagseguro.com` e o frontend distingue sandbox/simulação. Produção financeira exige implementação/configuração explícita do ambiente oficial, com testes do contrato e webhook; trocar só o token não basta.
6. Criar/verificar endpoints de prontidão e vivacidade sem dados sensíveis. Prontidão deve representar capacidade de atender tráfego; não depender de operação externa de pagamento em cada probe.
7. Criar CI: lint/build, testes Java relevantes e de segurança, suíte completa para release, MySQL isolado para migração/concorrência e build da imagem. Não há workflow `.github` presente no checkout avaliado.

Arquivos principais para a futura execução: `Dockerfile`, `application-prod.properties`, importadores em `src/main/java/VitaFortis/demo/config`, fluxo PagBank, health checks, workflows novos e configuração de proxy/deploy. Nenhum desses arquivos foi modificado nesta etapa de planejamento.

## 5. Plano de deploy e migração

| Etapa | Trabalho | Saída exigida |
|---|---|---|
| A — consultas | Executar a ordem da seção 1 e regressões | Evidência antes/depois e nenhuma perda de regra de negócio |
| B — prontidão | Resolver os achados de perfil, importadores, pagamentos, mídia e CI | Imagem reproduzível e checklist funcional aprovado |
| C — homologação destino | Contratar somente após aprovação; criar VM, MySQL e segredos separados; restaurar cópia sanitizada | Mesma imagem funcionando no destino, sem mensagens/cobranças reais |
| D — validação | Testar três perfis, login/logout, catálogo, favoritos, carrinho, pedido, estoque, cobrança/recuperação, mídia e backup/restauração | Relatório no destino e critérios de lançamento aprovados |
| E — corte | Preparar DNS/TLS e janela; bloquear novas escritas no ambiente antigo; finalizar/registrar pagamentos em voo; backup final; copiar/restaurar; validar Flyway e integridade | Somente uma aplicação escrevendo no catálogo/pedidos comerciais |
| F — publicação | Colocar destino apto, trocar roteamento/DNS, smoke da mesma imagem e liberar escritas | Loja funcional e gateway/webhook apontando ao destino correto |
| G — acompanhamento | Acompanhar erros, latência, estoque, pagamentos, e-mails e backups por 24–48 horas | Aceite operacional antes de desativar infraestrutura antiga |

Integridade do corte: contagens e amostras de produtos, preços, estoque, pedidos/status, usuários/perfis, saldos, cupons, configurações e blobs de mídia. Preservar histórico Flyway e chaves de idempotência. Não executar baseline/repair ou editar migração aplicada para forçar o destino a iniciar.

Backup é bloqueador concreto: na execução anterior a credencial local não conseguiu exportar o banco externo. É preciso obter um mecanismo autorizado e funcional de exportação/backup, restaurar em banco isolado e provar integridade antes de marcar o corte. Não existe migração segura baseada apenas no fato de um arquivo de backup ter sido criado.

Rollback: antes de liberar escritas no destino, pode-se manter origem intacta e reverter o roteamento conforme o ensaio. Depois de aceitar pedidos/pagamentos no destino, voltar ao banco antigo pode perder compras; exige plano de sincronização/reconciliação e nova janela. DNS ou imagem anterior, isoladamente, não revertem banco nem cobranças. Manter colunas aditivas ao reverter código e revalidar compatibilidade.

Publicações seguintes: testes → imagem por SHA → backup/compatibilidade de migração → candidata saudável → troca do proxy → smoke → acompanhamento. Um deploy em VM única pode interromper serviço ou invalidar sessões; definir a janela e o comportamento em vez de prometer zero downtime. Nunca executar dois consumidores de escrita/cobrança sem o protocolo de concorrência validado.

## 6. Operação da loja

- Responsável nomeado por atualizações do SO/Docker/JVM, alertas, incidentes, renovação de domínio e recuperação de backup.
- Monitorar erro HTTP, latência p95, CPU/RAM, pool de conexões, espera por locks, disco, falha de backup e pagamentos pendentes. Logs com correlação, sem senha, token, cartão ou conteúdo sensível do gateway.
- Proposta de recuperação para discutir: perda máxima de dados de 15 minutos (RPO) e restauração em até duas horas (RTO). Só prometer após escolher plano que suporte a estratégia e medir restauração. Backup diário sozinho não atende RPO de 15 minutos.
- Cópia externa criptografada, política de retenção e teste mensal de restauração; separar credencial de backup da credencial da aplicação. Confirmar retenção/recuperação do serviço contratado.
- Testar pagamentos oficiais, webhook autenticado/idempotente, notificações e reconciliação antes de abrir vendas. Não tratar pedido pendente como pago.
- Responsável comercial valida catálogo, preços, estoque, contatos, políticas e dados de homologação. Conteúdo de teste observado permanece decisão do proprietário, não deve ser apagado automaticamente.
- Definir atendimento de incidentes e procedimentos para pagamento incerto, divergência de estoque e recuperação de conta.

## 7. Próxima execução sugerida

Começar por instrumentar carrinho, listagem de pedidos e painel administrativo em MySQL isolado, depois busca/filtros e favoritos com volume. Entregar contagem SQL e p95 no ambiente equivalente ao destino. Em paralelo, usar este documento para escolher orçamento e quem cuidará da operação.

Escolha preliminar: AWS Lightsail/São Paulo com MySQL gerenciado, se a base estimada e os custos adicionais forem aceitáveis. Alternativa: DigitalOcean/Nova York, com teste de latência. Contratação, alteração de DNS, migração comercial e ativação de pagamentos reais exigem autorização específica; esta entrega é apenas planejamento.

## Fontes e validação desta entrega

Fontes do projeto: Dockerfile; application-prod.properties; AccountSessionFilter; repositórios de usuário/produto/favoritos; importadores de catálogo; PagBankSandboxClient; serviço/configuração de pagamento frontend; evidências do reteste de 14/12. Fontes comerciais foram consultadas ao vivo na data deste documento e podem mudar.

Referências adicionais: [MySQL gerenciado AWS e recuperação](https://docs.aws.amazon.com/lightsail/latest/userguide/amazon-lightsail-databases.html), [MySQL 8.4 na DigitalOcean](https://docs.digitalocean.com/products/databases/mysql/how-to/create/).

Entrega somente documental: revisão dos links, coerência com o código consultado e `git diff --check`. Sem nova suíte de testes, build, commit, push, deploy, migração ou contratação. Alterações preexistentes de README e FlywayRealDatabaseSafetyTest preservadas.
