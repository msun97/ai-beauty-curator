-- 리뷰 요약 품질 샘플 검수(NFR-AI-02) 시트 추출
-- 기준: 상품 20개 샘플에서 요약 문장의 90% 이상이 원문 리뷰로 뒷받침될 것 (20개 x 3줄 = 60문장 중 54문장 이상)
-- 실행 (CSV로 받기):
--   docker exec -i aibeauty-postgres psql -U <user> -d <db> --csv < backend/scripts/review-quality/02-summary-sample.sql > summary-sample.csv
--
-- 상품은 md5(id)순으로 20개를 고른다. 무작위에 가깝지만 다시 뽑아도 같은 상품이 나와 재검수 결과를 비교할 수 있다.
-- 근거 문장이 보낸 본문에 실제로 있는지는 응답 검사가 이미 확인하므로(docs/ERD.md 5장 응답 검사),
-- 검수자는 "근거 문장이 요약 문장의 주장을 뒷받침하는가"와 빈도 표현("대부분", "많은")이 아래 감성 분포와 맞는지만 본다.
-- 한 줄에 근거가 여러 개면 근거마다 한 행으로 나온다. 판정은 (product_id, line_no) 단위로 한다.

WITH sample AS (
    SELECT s.id AS summary_id, s.product_id
    FROM product_review_summaries s
    WHERE s.is_current AND s.status = 'SUCCESS'
    ORDER BY md5(s.product_id::text)
    LIMIT 20
),
sentiment AS (
    -- 요약 프롬프트 버전과 상관없이 상품의 성공한 리뷰별 분석 감성 분포 (빈도 표현 판정용)
    SELECT r.product_id,
           count(*) FILTER (WHERE a.sentiment = 'POSITIVE') AS positive,
           count(*) FILTER (WHERE a.sentiment = 'NEUTRAL')  AS neutral,
           count(*) FILTER (WHERE a.sentiment = 'NEGATIVE') AS negative
    FROM reviews r
    JOIN review_analyses a ON a.review_id = r.id AND a.status = 'SUCCESS'
    WHERE r.product_id IN (SELECT product_id FROM sample)
    GROUP BY r.product_id
)
SELECT p.id                                                   AS product_id,
       b.name                                                 AS brand,
       p.name                                                 AS product,
       s.prompt_version,
       s.model_name,
       s.analyzed_review_count,
       st.positive || '/' || st.neutral || '/' || st.negative AS sentiment_pos_neu_neg,
       l.line_no,
       l.content                                              AS summary_line,
       e.review_id,
       e.sentence                                             AS evidence_sentence,
       r.content                                              AS review_content
FROM sample sm
JOIN product_review_summaries s ON s.id = sm.summary_id
JOIN products p ON p.id = s.product_id
JOIN brands b ON b.id = p.brand_id
LEFT JOIN sentiment st ON st.product_id = p.id
JOIN review_summary_lines l ON l.summary_id = s.id
LEFT JOIN review_summary_evidences e ON e.summary_line_id = l.id
LEFT JOIN reviews r ON r.id = e.review_id
ORDER BY md5(p.id::text), l.line_no, e.id;
