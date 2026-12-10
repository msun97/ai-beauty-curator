-- 관리자 리뷰 숨김 (FR-ADM-05). 숨긴 리뷰는 상품 리뷰 목록·AI 분석·요약 근거·주제별 집계에서 빠진다.
-- visibility_changed_at: 숨기거나 되돌린 시각. 이 시각이 마지막 요약·집계보다 늦으면 다음 분석 실행 때 요약·집계를 다시 만든다.
ALTER TABLE reviews
    ADD COLUMN hidden                boolean     NOT NULL DEFAULT false,
    ADD COLUMN visibility_changed_at timestamptz;

CREATE INDEX ix_reviews_visibility_changed ON reviews (product_id, visibility_changed_at)
    WHERE visibility_changed_at IS NOT NULL;
