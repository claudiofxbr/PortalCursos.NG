-- Trilha de auditoria das trocas de e-mail feitas pelo painel administrativo.
-- Tabela própria (não reaproveita password_change_audit). Não guarda senha nem hash.
-- FKs com ON DELETE SET NULL: a auditoria sobrevive à remoção do usuário, com os nomes gravados.

CREATE TABLE IF NOT EXISTS email_change_audit (
    id                  BIGSERIAL PRIMARY KEY,
    target_user_id      BIGINT REFERENCES users(id) ON DELETE SET NULL,
    target_username     VARCHAR(100) NOT NULL,
    operator_user_id    BIGINT REFERENCES users(id) ON DELETE SET NULL,
    operator_username   VARCHAR(100) NOT NULL,
    old_email           VARCHAR(100) NOT NULL,
    new_email           VARCHAR(100) NOT NULL,
    student_synced      BOOLEAN NOT NULL DEFAULT FALSE,
    reason              VARCHAR(200) NOT NULL,
    created_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_email_change_audit_target ON email_change_audit (target_user_id);
