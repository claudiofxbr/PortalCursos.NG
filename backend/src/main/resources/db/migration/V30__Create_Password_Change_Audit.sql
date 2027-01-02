-- Trilha de auditoria das trocas de senha feitas pelo painel administrativo.
-- Guarda quem trocou, de qual conta, quando e o motivo. Nunca guarda senha nem hash.
-- Aditiva: cria tabela nova, sem alterar dados existentes.
-- As FKs usam ON DELETE SET NULL (mesmo padrão de V9/V22), para que a auditoria sobreviva
-- à remoção do usuário. Os nomes ficam gravados em colunas próprias para manter o registro legível.

CREATE TABLE IF NOT EXISTS password_change_audit (
    id                BIGSERIAL PRIMARY KEY,
    target_user_id    BIGINT REFERENCES users(id) ON DELETE SET NULL,
    target_username   VARCHAR(100) NOT NULL,
    operator_user_id  BIGINT REFERENCES users(id) ON DELETE SET NULL,
    operator_username VARCHAR(100) NOT NULL,
    reason            VARCHAR(200) NOT NULL,
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_password_change_audit_target ON password_change_audit (target_user_id);
