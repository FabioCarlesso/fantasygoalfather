-- Login com usuário e senha, ativação por link e gestão de usuários pelo ADMIN (#42).
-- O ADMIN cadastra cada participante; quem tem Gmail pode entrar também pelo Google.

ALTER TABLE usuario
    ADD COLUMN login             VARCHAR(40),
    ADD COLUMN senha_hash        VARCHAR(100),
    ADD COLUMN ativo             BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN tentativas_falhas INT     NOT NULL DEFAULT 0,
    ADD COLUMN bloqueado_ate     TIMESTAMPTZ;

-- E-mail passa a ser opcional (nem todos têm Gmail); quem nunca entrou não tem último acesso.
ALTER TABLE usuario ALTER COLUMN email DROP NOT NULL;
ALTER TABLE usuario ALTER COLUMN ultimo_acesso DROP NOT NULL;
ALTER TABLE usuario ALTER COLUMN ultimo_acesso DROP DEFAULT;

ALTER TABLE usuario
    ADD CONSTRAINT uk_usuario_login UNIQUE (login),
    ADD CONSTRAINT ck_usuario_login CHECK (login ~ '^[a-z0-9._-]{3,40}$'),
    ADD CONSTRAINT ck_usuario_identificacao CHECK (login IS NOT NULL OR email IS NOT NULL),
    ADD CONSTRAINT ck_usuario_tentativas CHECK (tentativas_falhas >= 0);

-- Links de uso único para definir a senha (ativação) ou trocá-la (redefinição).
-- Só o SHA-256 do token fica no banco.
CREATE TABLE token_acesso (
    id          BIGSERIAL   PRIMARY KEY,
    usuario_id  BIGINT      NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    hash        VARCHAR(64) NOT NULL,
    tipo        VARCHAR(12) NOT NULL,
    expira_em   TIMESTAMPTZ NOT NULL,
    usado_em    TIMESTAMPTZ,
    criado_por  BIGINT      REFERENCES usuario (id) ON DELETE SET NULL,
    criado_em   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_token_acesso_hash UNIQUE (hash),
    CONSTRAINT ck_token_acesso_tipo CHECK (tipo IN ('ATIVACAO', 'REDEFINICAO'))
);

CREATE INDEX ix_token_acesso_usuario ON token_acesso (usuario_id);

-- Convites viram usuários pré-cadastrados (o Google entra se houver usuário ativo com o e-mail).
INSERT INTO usuario (email, nome, papel, criado_em)
SELECT c.email, split_part(c.email, '@', 1), 'USER', c.criado_em
FROM convite c
WHERE NOT EXISTS (SELECT 1 FROM usuario u WHERE u.email = c.email);

DROP TABLE convite;
