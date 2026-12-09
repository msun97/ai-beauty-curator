-- 외부 관심도 수집 배치 (FR-TRD-06, docs/trend.md)

-- 수집 배치는 한 번에 하나만 돈다. 비정상 종료로 남은 RUNNING은 다음 실행이 FAILED로 정리한다
CREATE UNIQUE INDEX ux_trend_collection_batches_running ON trend_collection_batches (status) WHERE status = 'RUNNING';

-- 요청 간 상대값 보정용 공통 기준 키워드. 검색량이 크고 꾸준해 기준값이 0이 되거나 크게 흔들릴 일이 적다
INSERT INTO trend_keywords (group_name, keywords, is_anchor, updated_at)
VALUES ('기준: 화장품', ARRAY['화장품'], true, now());
