-- 피부 고민 분류 정의 (4주차, FR-PRF-01, docs/skin-classification.md)
--
-- 프로필 입력 화면에서 사용자가 자기 고민을 고를 수 있도록 고민마다 한 줄 설명을 둔다.
-- 설명은 "어떤 상태가 신경 쓰이는지"를 사용자 관점으로 적고, 치료·효능을 약속하는 표현은 쓰지 않는다 (화장품 표시·광고 기준).

ALTER TABLE skin_concerns ADD COLUMN description varchar(100);

UPDATE skin_concerns SET description = CASE code
    WHEN 'DRYNESS'    THEN '피부가 자주 당기거나 건조하게 느껴져요'
    WHEN 'TROUBLE'    THEN '뾰루지 같은 트러블이 자주 올라와요'
    WHEN 'OILINESS'   THEN '번들거림과 유분이 신경 쓰여요'
    WHEN 'PORE'       THEN '모공이 넓어 보이는 게 신경 쓰여요'
    WHEN 'DEAD_SKIN'  THEN '각질이 일어나거나 피부결이 거칠어요'
    WHEN 'REDNESS'    THEN '얼굴이 쉽게 붉어지거나 붉은기가 있어요'
    WHEN 'ELASTICITY' THEN '피부가 처져 보이거나 탄력이 떨어져 보여요'
    WHEN 'DULLNESS'   THEN '피부톤이 칙칙하고 생기가 없어 보여요'
END;

ALTER TABLE skin_concerns ALTER COLUMN description SET NOT NULL;
