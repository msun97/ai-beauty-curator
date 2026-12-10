-- 성분 검색(SearchQuery.ingredients)은 normalized_alias로 부분 일치(LIKE '%검색어%')를 찾는데,
-- trigram 인덱스는 alias에만 있어 매번 별칭 전체(약 5만 행)를 순차 탐색했다.
-- alias 인덱스는 이 검색 외에 쓰는 곳이 없어 normalized_alias 인덱스로 바꾼다.
-- 측정(로컬, 별칭 51,685행, '%나이아%'): Seq Scan 10.0ms → Bitmap Index Scan 0.2ms
-- 참고: trigram은 3글자 이상일 때만 인덱스를 쓴다. 1~2글자 검색어는 지금처럼 순차 탐색한다.
DROP INDEX IF EXISTS ix_ingredient_aliases_alias_trgm;
CREATE INDEX ix_ingredient_aliases_normalized_trgm ON ingredient_aliases USING gin (normalized_alias gin_trgm_ops);
