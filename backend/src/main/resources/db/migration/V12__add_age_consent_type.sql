-- 만 14세 이상 확인을 동의 기록에 남긴다 (FIX-011)
ALTER TABLE user_consents DROP CONSTRAINT ck_user_consents_type;
ALTER TABLE user_consents
    ADD CONSTRAINT ck_user_consents_type CHECK (consent_type IN ('AGE_OVER_14', 'TERMS', 'PRIVACY', 'SKIN_DATA'));
