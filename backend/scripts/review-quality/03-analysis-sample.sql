-- 리뷰별 분석(감성·주제·피부 고민) 샘플 확인 (6주차 "분석 품질 샘플 검토", 수치 기준 없음 - 참고 기록)
-- 실행 (CSV로 받기):
--   docker exec -i aibeauty-postgres psql -U <user> -d <db> --csv < backend/scripts/review-quality/03-analysis-sample.sql > analysis-sample.csv
--
-- 성공한 분석 50건을 md5(review_id)순으로 고른다 (다시 뽑아도 같은 리뷰).
-- 검수자는 원문을 읽고 감성, 주제별 감성, 근거 문장, 피부 고민이 맞는지 본다.

WITH sample AS (
    SELECT a.id AS analysis_id
    FROM review_analyses a
    WHERE a.status = 'SUCCESS'
    ORDER BY md5(a.review_id::text)
    LIMIT 50
)
SELECT r.id                                                         AS review_id,
       b.name                                                       AS brand,
       p.name                                                       AS product,
       a.prompt_version,
       a.model_name,
       r.content                                                    AS review_content,
       a.sentiment,
       (SELECT string_agg(t.topic || ':' || t.sentiment || ' "' || coalesce(t.evidence_sentence, '') || '"',
                          E'\n' ORDER BY t.id)
        FROM review_analysis_topics t
        WHERE t.analysis_id = a.id)                                 AS topics,
       (SELECT string_agg(c.code || ':' || rc.sentiment, ', ' ORDER BY c.code)
        FROM review_analysis_concerns rc
        JOIN skin_concerns c ON c.id = rc.concern_id
        WHERE rc.analysis_id = a.id)                                AS concerns
FROM sample sm
JOIN review_analyses a ON a.id = sm.analysis_id
JOIN reviews r ON r.id = a.review_id
JOIN products p ON p.id = r.product_id
JOIN brands b ON b.id = p.brand_id
ORDER BY md5(r.id::text);
