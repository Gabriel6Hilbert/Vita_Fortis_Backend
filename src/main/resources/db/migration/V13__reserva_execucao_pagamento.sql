ALTER TABLE pedido ADD COLUMN pagamento_execucao_id VARCHAR(36) NULL;
ALTER TABLE pedido ADD COLUMN pagamento_execucao_ate DATETIME(6) NULL;
ALTER TABLE pedido ADD COLUMN pagamento_status_provedor VARCHAR(20) NULL;
