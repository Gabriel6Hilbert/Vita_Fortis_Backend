CREATE TABLE IF NOT EXISTS configuracao_atendimento (
    id INT NOT NULL PRIMARY KEY,
    whatsapp VARCHAR(15) NOT NULL,
    telefone VARCHAR(15) NOT NULL,
    email VARCHAR(254) NOT NULL,
    horario VARCHAR(240) NOT NULL,
    mensagem VARCHAR(500) NOT NULL,
    whatsapp_ativo BOOLEAN NOT NULL,
    telefone_ativo BOOLEAN NOT NULL,
    email_ativo BOOLEAN NOT NULL,
    CONSTRAINT ck_configuracao_atendimento_unica CHECK (id = 1)
);
