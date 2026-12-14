# Como hospedar e manter a Vita Fortis pronta para vender

Proposta e preços de referência consultados em 14/12/2026. Nenhum serviço foi contratado. Aplicação atual: React e Java/Spring no mesmo Docker, banco MySQL, integração de e-mail e pagamento. Público presumido brasileiro; confirmar volume de vendas e orçamento antes da contratação.

## O que precisa existir

| Peça | O que faz | Onde fica / quem mantém |
|---|---|---|
| Domínio | Endereço próprio, como `sualoja.com.br` | Registro.br ou registrador escolhido; titularidade e renovação na empresa |
| DNS | Aponta o domínio para a aplicação e os serviços de e-mail | Cloudflare DNS ou provedor; configurações documentadas |
| HTTPS | Criptografa a conexão e permite cookies seguros | Proxy do servidor com certificado válido e renovação automática |
| Servidor da loja | Entrega páginas React, login, catálogo, carrinho, admin e API | Uma VM Linux com Docker, ligada continuamente; equipe cuida de SO, Docker e aplicação |
| Banco MySQL | Guarda clientes, pedidos, produtos, estoque, saldos, configurações e mídia já persistida | Preferencialmente gerenciado, separado do servidor e na mesma região; provedor cuida da infraestrutura do banco |
| Imagens e vídeos | Exibe o catálogo e a Home | Manter o armazenamento atual na primeira migração; object storage pode ser adicionado depois com mudança de código e migração |
| Backup | Permite recuperar dados e mídia após erro/falha | Backup do banco + cópia externa criptografada + restauração testada; snapshot da VM complementa, não substitui o banco |
| E-mail transacional | Envia recuperação de senha e atualizações de pedidos | Brevo já integrado; configurar remetente, domínio, limites e alertas |
| Caixa de e-mail | Recebe mensagens de clientes no endereço comercial | Serviço de caixa postal separado, se necessário; Brevo de envio não substitui uma caixa de entrada |
| Gateway | Cobra cartão/Pix e envia confirmação | PagBank em ambiente oficial após integração validada; conta comercial e taxas próprias |
| Monitoramento | Avisa quando site, banco, pagamento ou backup falham | Métricas, logs e alertas entregues a um responsável |
| Publicação | Instala versões novas e permite recuperação | GitHub + testes + imagem Docker por commit + procedimento de deploy/rollback |

O React já é servido pelo Spring. Portanto, não é obrigatório pagar uma segunda hospedagem para o frontend. Admin, área do cliente e colaborador fazem parte da mesma aplicação. Redis, balanceador e segundo servidor de aplicação entram somente quando houver necessidade de escalar/alta disponibilidade comprovada.

## Minha recomendação inicial

Uma aplicação de 4 GB/2 vCPU e um MySQL gerenciado separado de 2 GB como ponto de partida a validar por carga. Isso é dimensionamento inicial proposto, não garantia de usuários simultâneos ou vendas. Imagem Docker reproduzível; produção com perfil `prod`; banco e aplicação no mesmo provedor/região; credenciais fora do repositório; HTTPS até a origem.

Para reduzir incerteza de versão, DigitalOcean/Nova York é uma combinação já documentada com MySQL 8.4, compatível em major com o banco atual. Para aproximar a aplicação do público brasileiro, minha preferência geográfica é AWS/São Paulo, mas a disponibilidade da versão do banco e a cotação final precisam ser confirmadas no console. Não colocar a aplicação em São Paulo e manter o banco longe por conveniência: cada ida ao banco passa a atravessar essa distância.

### Orçamento 1 — DigitalOcean, início com banco gerenciado

| Componente | Referência mensal | Observação |
|---|---:|---|
| VM 4 GB / 2 vCPU | US$ 24,00 | Loja/API/Admin no mesmo Docker |
| MySQL gerenciado 2 GB / 1 vCPU | US$ 30,45 | Plano de um nó; não significa failover automático/HA |
| Backup diário da VM | US$ 7,20 | Modalidade percentual: 30% do valor da VM |
| DNS Cloudflare | US$ 0 | DNS não exige plano pago; outras funções têm planos próprios |
| HTTPS | US$ 0 de licença previsto | Certificado gratuito com renovação configurada; trabalho operacional continua necessário |
| E-mail transacional | US$ 0 ou a partir de US$ 9 | Gratuito tem limite diário; pago depende do volume/tier contratado |
| Cópia externa de backup/mídia | Reservar US$ 3 no exemplo | Provisão de orçamento; valor real depende de GB, retenção e operações |
| Monitoramento | US$ 0 de licença no exemplo | Métricas/logs locais com limites; serviço externo/retensão extra é cotação adicional |

Subtotal dos três componentes de infraestrutura: **US$ 61,65/mês**. Exemplo com reserva externa de US$ 3 e e-mail de US$ 9: **US$ 73,65/mês**. Esse total é um cenário explícito, não fatura garantida. Somar domínio anual, impostos/câmbio, eventuais excedentes, caixa postal e manutenção humana.

O orçamento supõe um banco novo que substituirá o atual após a migração. Se for mantido o banco Aiven atual, substituir a linha do MySQL pela fatura real da conta Aiven e medir a distância até a aplicação. Não contratar outro banco automaticamente. Durante o corte pode haver cobrança temporária dos dois ambientes; encerrar o antigo somente após o aceite e o plano de recuperação.

Alternativa menor: banco de 1 GB a partir de US$ 15,15/mês reduz a base, mas precisa de ensaio de capacidade, retenção de mídia e recuperação. O plano indicado não é promessa de alta disponibilidade. Para standby/HA, cotar a edição e topologia atuais do banco e adicionar redundância da aplicação.

Fontes: [VM e modalidade de backup](https://www.digitalocean.com/pricing/droplets), [banco](https://www.digitalocean.com/pricing/managed-databases), [versão MySQL](https://docs.digitalocean.com/products/databases/mysql/how-to/create/), [limitações atuais da edição MySQL](https://docs.digitalocean.com/products/databases/mysql/).

### Orçamento 2 — AWS Lightsail em São Paulo

Referência de lista: VM de 4 GB/2 vCPU por US$ 24/mês + banco gerenciado criptografado de 2 GB por US$ 30/mês = **US$ 54/mês de base**. Adicionar snapshots/cópia externa, e-mail, domínio, eventuais excedentes e manutenção. Reservar US$ 65–85/mês para um primeiro cenário de planejamento, sujeito aos volumes e à confirmação regional; essa faixa não é preço de um pacote vendido pela AWS.

A documentação Lightsail consultada ainda lista MySQL 8.0 em parte das páginas. Antes de escolher essa combinação, verificar a oferta 8.4 na região via console/API e ensaiar o restore. Se não estiver disponível, cotar RDS MySQL 8.4 na mesma região ou escolher outro destino; os US$ 54 acima não se aplicam à alternativa RDS. Não fazer downgrade do banco comercial para caber no plano.

Fonte: [preços Lightsail](https://aws.amazon.com/lightsail/pricing/), [regiões](https://docs.aws.amazon.com/lightsail/latest/userguide/understanding-regions-and-availability-zones-in-amazon-lightsail.html), [versões documentadas Lightsail](https://docs.aws.amazon.com/lightsail/latest/userguide/amazon-lightsail-choosing-a-database.html).

### Orçamento 3 — VPS administrada por nós/equipe

VPS + MySQL próprio pode reduzir a mensalidade do fornecedor, mas transfere atualização, tuning, recuperação, segurança e plantão para quem administra. Cotar Hetzner/Ashburn como comparação, incluindo segundo host de banco, armazenamento, IPv4 e backups. Não comparar apenas o preço de uma VM com o total de uma solução que já inclui banco gerenciado.

Uma única VM com aplicação e MySQL é possível como opção econômica, com backup externo e limites explícitos; uma falha derruba tudo e a disputa por RAM/IO aumenta. Não é a configuração inicial que recomendo para esta loja com pedidos/pagamentos. Não há orçamento validado para Hetzner nesta entrega. [Regiões oficiais](https://docs.hetzner.com/cloud/general/locations/).

## Custos que não devem ficar escondidos

- **Domínio `.com.br`: R$ 40/ano** na referência consultada. É renovação anual, não mensal; confirmar categoria e preço no ato. [Registro.br](https://registro.br/dominio/).
- **Câmbio e tributos:** a cobrança internacional em US$ vira reais pela regra do cartão/banco, acrescida de impostos aplicáveis. Usar `total em US$ × câmbio efetivo + tributos`; não fixar conversão em reais sem cotação.
- **Gateway:** taxas por cartão/Pix, parcelamento, antecipação e eventuais disputas são contrato financeiro separado. Não estão no custo da hospedagem.
- **E-mail:** Brevo grátis oferece 300 envios/dia; o Starter parte de US$ 9 e depende do tier. Dimensionar recuperação, pedidos e eventuais campanhas juntos. Caixa postal comercial, SMS e WhatsApp podem gerar custo próprio. [Brevo](https://help.brevo.com/hc/en-us/articles/208589409-About-Brevo-s-pricing-plans).
- **Armazenamento:** depende do tamanho dos vídeos, imagens e retenção de backups. Exemplo futuro em R2 Standard: preço anunciado de US$ 0,0185/GB-mês para novas adesões a partir de 01/01/2027; há franquia e cobrança de operações. A página registra transição de preços, por isso conferir a data da contratação. [R2](https://developers.cloudflare.com/r2/pricing/).
- **Homologação:** máquina/banco separados durante validação e manutenção. Não incluídos nos totais acima; podem ser criados por período e destruídos após testes, com custo medido.
- **CI, logs, tráfego e retenção:** franquias podem ser suficientes inicialmente, mas excedentes são cobrados conforme fornecedor.
- **Manutenção humana:** implantação inicial e suporte recorrente são contratação/horas de trabalho separadas. Não há preço de prestador acordado nesta conversa. Provedor gerenciado de banco não corrige bugs de checkout nem decide divergência de estoque.

## Quem faz o quê depois do lançamento

| Responsável | Atividades |
|---|---|
| Empresa/proprietário | Ser titular das contas/domínio, aprovar despesas, manter cartão e dados comerciais, escolher gateway/remetente, definir atendimento |
| Provedor da VM | Hardware, rede e infraestrutura física |
| Provedor do banco gerenciado | Infraestrutura e tarefas contratadas de banco; retenção/manutenção conforme o plano |
| Equipe técnica contratada/responsável definido | Atualizar SO/Docker/JVM, publicar versões, monitorar, atender incidentes, testar restauração, manter integrações e segurança da aplicação |
| Operação da loja | Conferir pedidos/pagamentos, estoque, e-mails de clientes, devoluções e exceções financeiras |

Rotina proposta: alertas contínuos; conferência diária de backups/pagamentos pendentes; atualização programada e revisão de custos mensais; restauração de teste mensal e após mudanças importantes. Definir quem recebe os alertas, em que horário atende e qual é o prazo de resposta contratado.

## Como sair do ambiente atual

1. Concluir consultas, integração oficial de pagamento e preparação do perfil de produção.
2. Escolher fornecedor/região/plano, confirmar MySQL e aprovar orçamento completo.
3. Garantir acesso de backup/exportação ao banco atual. A tentativa anterior de backup externo foi recusada pela credencial local: resolver e provar restauração antes da migração.
4. Criar homologação no destino com cópia sanitizada, sem mensagens ou cobranças reais.
5. Publicar a mesma imagem candidata, medir carga e testar login, catálogo, carrinho, cupons, pedidos, três perfis, mídia e pagamentos autorizados.
6. Preparar domínio/DNS/HTTPS, segredos, remetente de e-mail e webhook do gateway.
7. Fazer corte em janela definida: interromper novas escritas antigas, registrar pagamentos em voo, exportar/validar, restaurar e liberar somente um ambiente comercial para escrita.
8. Verificar versão, preços/estoque/pedidos, pagamentos e notificações; acompanhar 24–48 horas antes de retirar a infraestrutura antiga.

Rollback depois de receber vendas no destino exige reconciliação; apontar o DNS ao banco antigo pode perder pedidos. Para publicações normais, guardar a imagem anterior e manter migrações compatíveis. Uma VM de aplicação e banco sem standby continuam tendo pontos únicos de falha; redundância exige orçamento próprio.

## O que precisa estar pronto para abrir vendas

Gateway oficial e webhook validados; backup restaurável; perfil prod; importações automáticas controladas; dados de teste revisados pelo proprietário; domínio/HTTPS; e-mail autenticado; isolamento de perfis; estoque/cupom/revisão corretos; alertas e responsável técnico; procedimento de incidentes e rollback. O gateway atual no código usa sandbox: hospedagem nova por si só não habilita cobrança comercial.

Recomendação de orçamento para decidir: planejar **cerca de US$ 65–85/mês de infraestrutura/serviços iniciais**, mais domínio, manutenção humana, tributos, caixa postal se houver e taxas de venda. Confirmar a cesta exata e os testes antes de contratar. O cenário DigitalOcean detalhado mostra de onde sai esse valor; AWS permanece condicionado à compatibilidade do banco.
