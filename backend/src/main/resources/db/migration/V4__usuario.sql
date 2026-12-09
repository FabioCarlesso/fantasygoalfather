-- Contas de usuário e lista de convites (#9).
-- Só e-mails convidados (ou listados em APP_ADMIN_EMAILS) criam conta no primeiro login com Google.

CREATE TABLE usuario (
    id            BIGSERIAL    PRIMARY KEY,
    email         VARCHAR(320) NOT NULL,
    nome          VARCHAR(200) NOT NULL,
    foto          VARCHAR(1000),
    papel         VARCHAR(10)  NOT NULL DEFAULT 'USER',
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    ultimo_acesso TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_usuario_email UNIQUE (email),
    CONSTRAINT ck_usuario_papel CHECK (papel IN ('USER', 'ADMIN')),
    CONSTRAINT ck_usuario_email_minusculo CHECK (email = lower(email))
);

CREATE TABLE convite (
    id          BIGSERIAL    PRIMARY KEY,
    email       VARCHAR(320) NOT NULL,
    criado_por  BIGINT       REFERENCES usuario (id) ON DELETE SET NULL,
    criado_em   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_convite_email UNIQUE (email),
    CONSTRAINT ck_convite_email_minusculo CHECK (email = lower(email))
);
