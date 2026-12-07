-- 리뷰 요약 품질 샘플 검수(NFR-AI-02) 준비 상태 확인
-- 실행: docker exec -i aibeauty-postgres psql -U <user> -d <db> < backend/scripts/review-quality/01-readiness.sql
-- 검수에는 현재 요약(is_current, SUCCESS)이 있는 상품이 20개 이상 필요하다.

-- 1. 리뷰 분석 상태별 건수 (EXCLUDED = 개인정보 때문에 분석에서 뺀 리뷰)
SELECT analysis_status, count(*) AS reviews
FROM reviews
GROUP BY analysis_status
ORDER BY analysis_status;

-- 2. 상품별 리뷰 수와 요약 상태 (요약은 근거 문장 있는 분석 리뷰 3건 이상일 때만 만든다)
SELECT p.id,
       b.name                                                    AS brand,
       p.name                                                    AS product,
       count(r.id)                                               AS reviews,
       count(r.id) FILTER (WHERE r.analysis_status = 'DONE')     AS analyzed,
       count(r.id) FILTER (WHERE r.analysis_status = 'FAILED')   AS failed,
       count(r.id) FILTER (WHERE r.analysis_status = 'EXCLUDED') AS excluded,
       (SELECT s.status
        FROM product_review_summaries s
        WHERE s.product_id = p.id
        ORDER BY s.analyzed_at DESC, s.id DESC
        LIMIT 1)                                                 AS last_summary_status,
       EXISTS (SELECT 1
               FROM product_review_summaries s
               WHERE s.product_id = p.id AND s.is_current)       AS has_current_summary
FROM products p
JOIN brands b ON b.id = p.brand_id
LEFT JOIN reviews r ON r.product_id = p.id
GROUP BY p.id, b.name, p.name
HAVING count(r.id) > 0
ORDER BY p.id;

-- 3. 검수 가능한 상품 수 (20 이상이어야 한다)
SELECT count(*) AS products_with_current_summary
FROM product_review_summaries
WHERE is_current AND status = 'SUCCESS';
