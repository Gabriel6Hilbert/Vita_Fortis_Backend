ALTER TABLE home_secao ADD COLUMN video_url VARCHAR(500);
CREATE TABLE home_rodape (
 id BIGINT NOT NULL PRIMARY KEY,
 titulo VARCHAR(100) NOT NULL,
 central_atendimento VARCHAR(100) NOT NULL,
 perguntas_frequentes VARCHAR(100) NOT NULL,
 todas_politicas VARCHAR(100) NOT NULL,
 privacidade VARCHAR(100) NOT NULL,
 cookies VARCHAR(100) NOT NULL,
 termos_compra VARCHAR(100) NOT NULL,
 entrega_retirada VARCHAR(100) NOT NULL,
 trocas_devolucoes VARCHAR(100) NOT NULL
);
INSERT INTO home_rodape VALUES (1,'Ajuda e políticas','Central de Atendimento','Perguntas frequentes','Todas as políticas','Privacidade','Cookies','Termos de compra','Entrega e retirada','Trocas e devoluções');
CREATE TABLE home_video (
 nome VARCHAR(41) NOT NULL PRIMARY KEY,
 content_type VARCHAR(20) NOT NULL,
 conteudo LONGBLOB NOT NULL
);
