-- Distingue token consumido por rotação (reuso = possível roubo) de token revogado por logout/troca de senha.
ALTER TABLE refresh_tokens ADD COLUMN rotated BOOLEAN NOT NULL DEFAULT FALSE;
-- Não há como saber o motivo das revogações antigas: mantém o comportamento anterior para elas.
UPDATE refresh_tokens SET rotated = TRUE WHERE revoked_at IS NOT NULL;
