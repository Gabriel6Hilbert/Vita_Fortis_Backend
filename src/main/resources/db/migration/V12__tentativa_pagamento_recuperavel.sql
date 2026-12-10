ALTER TABLE pedido ADD COLUMN chave_idempotencia VARCHAR(36) NULL;
ALTER TABLE pedido ADD COLUMN id_pedido_provedor VARCHAR(100) NULL;
ALTER TABLE pedido ADD COLUMN pix_expira_em VARCHAR(40) NULL;
ALTER TABLE pedido ADD COLUMN pagamento_comprador VARCHAR(1500) NULL;
ALTER TABLE pedido ADD COLUMN assinatura_revisao VARCHAR(64) NULL;
CREATE UNIQUE INDEX uk_pedido_idempotencia ON pedido(chave_idempotencia);
