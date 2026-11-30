-- 추천 제외 내역 (5주차 제외 정책, FR-REC-04·07, docs/scoring.md)
--
-- excluded_count(총 제외 수)만으로는 "기피 성분 8개, 관심 없어요 2개, 성분 정보 부족 3개"처럼 이유별 안내를 다시 보여줄 수 없어
-- 이유별 개수를 함께 저장한다. 예: {"AVOIDED_INGREDIENT": 8, "NOT_INTERESTED": 2, "INSUFFICIENT_DATA": 3}
-- 키는 ExclusionReason 이름. excluded_count는 이 값들의 합과 같게 저장한다.

ALTER TABLE recommendations ADD COLUMN exclusion_summary jsonb NOT NULL DEFAULT '{}';

COMMENT ON COLUMN recommendations.exclusion_summary IS '추천 제외 이유별 개수 (ExclusionReason 이름 → 개수)';
COMMENT ON COLUMN recommendations.excluded_count IS '추천에서 제외한 상품 수 (exclusion_summary 값의 합)';
