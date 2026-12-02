-- 소셜 로그인 (FIX-010, FR-AUTH-06, ADR-005)

-- 소셜로만 가입한 회원은 비밀번호가 없다. 비밀번호 재설정으로 나중에 만들 수 있다
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;

-- 회원과 소셜 계정의 연결. 소셜 계정 하나는 회원 하나에만, 회원 하나는 제공자별로 계정 하나만 연결된다
CREATE TABLE user_social_accounts (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id          bigint       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    provider         varchar(20)  NOT NULL,
    provider_user_id varchar(255) NOT NULL,
    created_at       timestamptz  NOT NULL,
    CONSTRAINT uk_user_social_accounts_provider_user UNIQUE (provider, provider_user_id),
    CONSTRAINT uk_user_social_accounts_user_provider UNIQUE (user_id, provider),
    CONSTRAINT ck_user_social_accounts_provider CHECK (provider IN ('GOOGLE'))
);

-- 소셜 첫 로그인 후 약관 동의를 받기 전까지의 1회용 가입 티켓 (토큰은 해시만 저장)
CREATE TABLE oauth_signup_tickets (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    token_hash       varchar(64)  NOT NULL,
    provider         varchar(20)  NOT NULL,
    provider_user_id varchar(255) NOT NULL,
    email            varchar(254) NOT NULL,
    expires_at       timestamptz  NOT NULL,
    used_at          timestamptz,
    created_at       timestamptz  NOT NULL,
    CONSTRAINT uk_oauth_signup_tickets_hash UNIQUE (token_hash),
    CONSTRAINT ck_oauth_signup_tickets_provider CHECK (provider IN ('GOOGLE')),
    CONSTRAINT ck_oauth_signup_tickets_email_lower CHECK (email = lower(email))
);
CREATE INDEX ix_oauth_signup_tickets_expires ON oauth_signup_tickets (expires_at);
