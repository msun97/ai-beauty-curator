-- 궁합 점수 규칙 v1.0 (5주차, 기획서 5.2·5.3, FR-REC-01·07, docs/scoring.md)
--
-- weights: 항목별 가중치 (합 100). 정보가 없어 계산에서 뺀 항목은 남은 항목 가중치로 다시 나눈다.
-- thresholds:
--   good                    이 점수 이상이면 "잘 맞아요", 미만이면 "확인 필요"
--   minAvailableWeight      남은 가중치가 이보다 작으면 점수로 판정하지 않고 "확인 필요"
--   preferredOne            선호 성분 1개일 때 점수 (2개 이상 100, 0개 0)
--   priceTolerance          예산을 이 비율 이내로 벗어나면 가격 점수 priceNear
--   priceNear               예산 근처일 때 가격 점수
--   reviewMinSamples        분석 리뷰가 이보다 적으면 리뷰 가중치에 reviewSmallSampleFactor를 곱하고 "참고용" 표시 (FR-REC-08)
--   reviewSmallSampleFactor
-- 규칙을 바꿀 때는 이 행을 고치지 않고 새 버전을 추가해 활성을 옮긴다 (결과 재현성 - FR-REC-07).

INSERT INTO rule_versions (version, weights, thresholds, change_note, is_active, created_at)
VALUES (
    'v1.0',
    '{"concern": 35, "skinType": 25, "preferred": 20, "price": 10, "review": 10}',
    '{"good": 70, "minAvailableWeight": 40, "preferredOne": 70, "priceTolerance": 0.2, "priceNear": 50,
      "reviewMinSamples": 10, "reviewSmallSampleFactor": 0.5}',
    '초기 규칙. 민감성은 점수에 넣지 않고 안내만 한다. 리뷰 경향은 리뷰 분석(6주차) 전까지 계산에서 뺀다.',
    true,
    now()
);
