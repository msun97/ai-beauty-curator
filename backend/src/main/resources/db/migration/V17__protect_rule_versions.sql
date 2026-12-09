-- 궁합 점수 규칙 버전은 만든 뒤 고치지 않는다 (결과 재현성 - FR-REC-07, docs/scoring.md 9장).
-- 바꿀 수 있는 것은 활성 여부(is_active)뿐이다. 내용을 바꾸려면 새 버전을 만들어 활성을 옮긴다.
-- 추천에 쓰인 버전은 recommendations.rule_version_id FK 때문에 지울 수 없다.

CREATE FUNCTION prevent_rule_version_change() RETURNS trigger AS $$
BEGIN
    IF NEW.version IS DISTINCT FROM OLD.version
        OR NEW.weights IS DISTINCT FROM OLD.weights
        OR NEW.thresholds IS DISTINCT FROM OLD.thresholds
        OR NEW.change_note IS DISTINCT FROM OLD.change_note
        OR NEW.created_by IS DISTINCT FROM OLD.created_by AND NEW.created_by IS NOT NULL
        OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION '규칙 버전 %은(는) 고칠 수 없습니다. 새 버전을 만들어 주세요', OLD.version
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER tg_rule_versions_immutable
    BEFORE UPDATE ON rule_versions
    FOR EACH ROW EXECUTE FUNCTION prevent_rule_version_change();
