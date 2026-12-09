# ERD (데이터베이스 설계)

- 기준 문서: 요구사항 명세서 (FR 61개, NFR 41개)
- DB: PostgreSQL 17
- 상태: 확정 (마이그레이션 V2 회원·인증, V3~V7 나머지 테이블)

## 0. 설계 원칙

| 원칙 | 내용 | 관련 요구사항 |
|---|---|---|
| 원본과 가공 결과 분리 | 리뷰 원문과 AI 분석 결과, 외부 검색량 원본과 트렌드 점수를 서로 다른 테이블에 저장해, 분석 방식이 바뀌어도 원본에서 다시 계산할 수 있게 함 | FR-REV-07, FR-TRD-06 |
| 재현 가능성 | 추천 결과에 규칙 버전과 프로필 스냅샷을, 트렌드 스냅샷에 산정 방식과 가중치를 함께 저장 | FR-REC-07, FR-TRD-03 |
| 행동 데이터 분리 | 행동 로그에는 `user_id` 대신 계정과 분리된 `actor_key`만 저장. 탈퇴 시 계정이 삭제되면 행동 로그와의 연결이 끊어짐 | NFR-PRIV-04, 05 |
| 출처 기록 | 상품·리뷰·트렌드 데이터는 `data_sources`를, 성분 설명은 자체 출처 컬럼을 가짐 | NFR-LEG-02 |
| 코드 값 | PostgreSQL ENUM 대신 `varchar + CHECK 제약`으로 관리 (값 추가 시 마이그레이션이 단순함) | NFR-MNT-03 |

공통 규칙: PK는 `bigint generated always as identity`, 시각은 `timestamptz`, 금액은 원 단위 `integer`, 테이블·컬럼명은 snake_case.

## 1. 전체 구조

```mermaid
flowchart LR
    subgraph 회원
        U[users]
    end
    subgraph 프로필
        P[user_skin_profiles] --- UC[user_skin_concerns]
        P --- UI[user_interest_categories]
        UP[user_ingredient_preferences]
    end
    subgraph 카탈로그
        PR[products] --- PI[product_ingredients]
        PI --- I[ingredients]
        I --- IA[ingredient_aliases]
    end
    subgraph 리뷰
        R[reviews] --- RA[review_analyses]
        RS[product_review_summaries]
    end
    subgraph 추천
        REC[recommendations] --- RI[recommendation_items]
        RV[rule_versions]
    end
    subgraph 트렌드
        TK[trend_keywords] --- ST[search_trend_data]
        TS[trend_snapshots]
        PA[product_actions]
    end
    U --> P
    U --> UP --> I
    PR --> R
    PR --> RS
    U --> REC --> RV
    RI --> PR
    TK --> PR
    TK --> I
    PA -. actor_key .-> U
```

## 2. 회원·인증

```mermaid
erDiagram
    users ||--o{ user_consents : "동의"
    users ||--o{ password_reset_tokens : "재설정"
    users ||--o{ refresh_tokens : "로그인 세션"
    users ||--o{ user_social_accounts : "소셜 계정 연결"
    oauth_signup_tickets {
        bigint id PK
        varchar token_hash UK "SHA-256, 원문 저장 안 함"
        varchar provider "GOOGLE"
        varchar provider_user_id "구글 sub"
        varchar email "구글이 인증한 이메일 (소문자)"
        timestamptz expires_at "발급 + 10분"
        timestamptz used_at "1회 사용"
        timestamptz created_at
    }
    login_attempts {
        char email_key PK "이메일 HMAC-SHA256, 원문 저장 안 함"
        int failed_count
        timestamptz locked_until
        timestamptz updated_at
    }

    users {
        bigint id PK
        varchar email UK
        varchar password_hash "소셜 전용 계정은 NULL"
        varchar nickname
        varchar role "USER | ADMIN"
        uuid actor_key UK "행동 로그용 가명 키"
        timestamptz password_changed_at
        timestamptz created_at
        timestamptz updated_at
    }
    user_consents {
        bigint id PK
        bigint user_id FK
        varchar consent_type "AGE_OVER_14 | TERMS | PRIVACY | SKIN_DATA"
        varchar terms_version
        timestamptz agreed_at
        timestamptz withdrawn_at
    }
    user_social_accounts {
        bigint id PK
        bigint user_id FK
        varchar provider "GOOGLE"
        varchar provider_user_id "구글 sub (provider와 함께 UK)"
        timestamptz created_at
    }
    password_reset_tokens {
        bigint id PK
        bigint user_id FK
        varchar token_hash UK
        timestamptz expires_at "발급 + 30분"
        timestamptz used_at "1회 사용"
        timestamptz created_at
    }
    refresh_tokens {
        bigint id PK
        bigint user_id FK
        varchar token_hash UK "SHA-256, 원문 저장 안 함"
        uuid family_id "로그인 1회에서 이어진 토큰 묶음"
        timestamptz expires_at "발급 + 14일"
        timestamptz used_at "재발급에 사용된 시각"
        timestamptz revoked_at
        varchar revoked_reason "LOGOUT | PASSWORD_RESET | REUSE_DETECTED"
        timestamptz created_at
    }
```

| 항목 | 설계 내용 | 요구사항 |
|---|---|---|
| 이메일 중복 | `lower(email)`에 유니크 인덱스 | FR-AUTH-01 |
| 로그인 제한 | 이메일 기준 `login_attempts`에서 `failed_count`가 5회가 되면 `locked_until` 설정. 회원과 FK 없이 가입하지 않은 이메일도 똑같이 기록해 가입 여부가 드러나지 않게 함. 키는 이메일 HMAC 값이며 하루 지난 행은 정리 (FIX-006) | FR-AUTH-02 |
| 동의 분리 | 피부 정보 동의(`SKIN_DATA`)를 별도 행으로 저장하고 약관 버전을 기록 | FR-AUTH-01, NFR-PRIV-01 |
| 연령 확인 | 만 14세 이상 확인(`AGE_OVER_14`)도 동의 행으로 남긴다. 만 14세 미만은 가입 불가 | FIX-011, NFR-LEG-04 |
| 동의 철회 | 피부 정보 동의를 철회하면 동의 행에 `withdrawn_at`을 남기고(행은 보존), 피부 프로필·고민·관심 카테고리·선호/기피 성분·추천 결과(`profile_snapshot` 포함)를 삭제. 다시 동의하면 새 동의 행 추가 | FIX-013, NFR-PRIV-01 |
| 소셜 로그인 | 소셜 계정은 `(provider, provider_user_id)`로 찾고, 회원 하나에 제공자별 한 계정만 연결(`UNIQUE(user_id, provider)`). 첫 로그인은 회원을 바로 만들지 않고 `oauth_signup_tickets`(10분, 1회용)를 발급해 약관 동의 후 가입. 같은 이메일의 기존 회원은 구글이 이메일을 인증한 경우에만 자동 연결. 소셜 전용 계정은 `password_hash`가 NULL ([ADR-005](decisions/ADR-005-소셜-로그인.md)) | FR-AUTH-06, FIX-010 |
| 비밀번호 재설정 | 토큰 원문이 아닌 해시만 저장. 재설정 완료 시 해당 사용자의 `refresh_tokens`를 모두 `revoked_at` 처리 | FR-AUTH-05 |
| 탈퇴 | `users` 행을 삭제하고 프로필·북마크 등은 `ON DELETE CASCADE`로 함께 삭제. 행동 로그는 `actor_key`로만 연결되어 있어 개인 식별이 불가능해짐. FK가 없는 `email_verifications`·`oauth_signup_tickets`(이메일 원문)·`login_attempts`(이메일 HMAC)도 함께 지운다. `user_social_accounts`는 CASCADE로 지워진다. `users`를 참조하는 FK는 모두 CASCADE 또는 SET NULL이어야 한다(테스트로 확인) | FR-AUTH-04, FIX-012 |

> 인증 방식은 JWT Access Token + Refresh Token으로 확정했습니다 ([ADR-004](decisions/ADR-004-인증-JWT.md)). Access Token은 DB에 저장하지 않고, Refresh Token만 해시로 저장합니다. Refresh Token은 재발급할 때마다 새 토큰으로 교체하며, 이미 사용된 토큰이 다시 들어오면 탈취로 보고 같은 `family_id`의 토큰을 모두 폐기합니다.

## 3. 피부 프로필

```mermaid
erDiagram
    users ||--o| user_skin_profiles : "1:1"
    users ||--o{ user_skin_concerns : ""
    skin_concerns ||--o{ user_skin_concerns : ""
    users ||--o{ user_interest_categories : ""
    categories ||--o{ user_interest_categories : ""
    users ||--o{ user_ingredient_preferences : ""
    ingredients ||--o{ user_ingredient_preferences : ""

    user_skin_profiles {
        bigint user_id PK,FK
        varchar skin_type "DRY | OILY | COMBINATION | NORMAL"
        boolean is_sensitive
        int budget_min
        int budget_max
        timestamptz created_at
        timestamptz updated_at
    }
    skin_concerns {
        bigint id PK
        varchar code UK "DRYNESS, TROUBLE, OILINESS ..."
        varchar name
        int display_order
    }
    user_skin_concerns {
        bigint user_id PK,FK
        bigint concern_id PK,FK
    }
    categories {
        bigint id PK
        varchar code UK
        varchar name
        int display_order
    }
    user_interest_categories {
        bigint user_id PK,FK
        bigint category_id PK,FK
    }
    user_ingredient_preferences {
        bigint user_id PK,FK
        bigint ingredient_id PK,FK
        varchar preference_type "PREFERRED | AVOIDED"
        timestamptz created_at
    }
```

| 항목 | 설계 내용 | 요구사항 |
|---|---|---|
| 선호·기피 동시 등록 방지 | PK를 `(user_id, ingredient_id)`로 두어 한 성분은 선호와 기피 중 하나만 가능 | FR-PRF-03 |
| 개수 제한 | 고민 최대 3개, 기피 20개, 선호 10개, 예산 0~100만 원(최소 ≤ 최대는 DB 제약도 있음)은 애플리케이션에서 검증. 프로필 저장은 전체 교체(고민·관심 카테고리 행을 지우고 다시 넣음). 선호·기피 등록은 `users` 행을 잠그고 세어 동시 요청에도 넘지 않는다 | FR-PRF-01~03 |
| 가입 전 프로필 | 비회원이 입력한 프로필은 DB에 저장하지 않고 브라우저에 임시 보관, 가입 완료 시 저장 | FR-PRF-05, NFR-PRIV-01 |
| 기준 코드 | 화면 시안 기준으로 마이그레이션(V3)에서 함께 입력. 피부 고민 8개: `DRYNESS` 건조, `TROUBLE` 트러블, `OILINESS` 유분, `PORE` 모공, `DEAD_SKIN` 각질, `REDNESS` 붉은기, `ELASTICITY` 탄력, `DULLNESS` 칙칙함. 카테고리 6개: `TONER`, `SERUM`, `CREAM`, `SUNCARE`, `CLEANSING`, `MASK`. 고민별 화면 설명(`description`)은 V13에서 추가. 분류·태깅 기준은 [skin-classification.md](skin-classification.md) | FR-PRF-01, FR-PRD-01 |
| 프로필 변경 이력 | 별도 이력 테이블을 두지 않음. 추천 결과 재현에 필요한 프로필은 `recommendations.profile_snapshot`에 함께 저장 | FR-REC-07 |

## 4. 성분·상품

```mermaid
erDiagram
    ingredients ||--o{ ingredient_aliases : "별칭"
    brands ||--o{ products : ""
    categories ||--o{ products : ""
    data_sources ||--o{ products : "출처"
    products ||--o{ product_ingredients : "전성분"
    ingredients |o--o{ product_ingredients : "매칭"
    products ||--o{ product_skin_types : ""
    products ||--o{ product_concern_tags : ""
    skin_concerns ||--o{ product_concern_tags : ""

    ingredients {
        bigint id PK
        varchar standard_name UK "표준명"
        varchar inci_name
        text description "일반적 특성"
        varchar source_name
        varchar source_url
        date verified_at "확인일"
        timestamptz created_at
        timestamptz updated_at
    }
    ingredient_aliases {
        bigint id PK
        bigint ingredient_id FK
        varchar alias
        varchar normalized_alias UK "공백·기호 제거 후 비교용"
    }
    brands {
        bigint id PK
        varchar name UK
    }
    products {
        bigint id PK
        bigint brand_id FK
        bigint category_id FK
        bigint data_source_id FK
        varchar name
        text description
        varchar image_url
        varchar volume
        int price "현재가"
        timestamptz price_updated_at
        varchar ingredient_status "COMPLETE | INCOMPLETE"
        varchar status "ACTIVE | HIDDEN"
        varchar source_url "상품 정보를 가져온 페이지"
        date source_collected_at
        timestamptz created_at
        timestamptz updated_at
    }
    product_ingredients {
        bigint product_id PK,FK
        int display_order PK "전성분 표시 순서"
        bigint ingredient_id FK "매칭 실패 시 NULL"
        varchar raw_name "제품에 표기된 이름 그대로"
    }
    product_skin_types {
        bigint product_id PK,FK
        varchar skin_type PK
    }
    product_concern_tags {
        bigint product_id PK,FK
        bigint concern_id PK,FK
    }
    data_sources {
        bigint id PK
        varchar name UK
        varchar source_type "PUBLIC_DATA | FILE | API | MANUAL"
        varchar url
        text usage_terms "이용 조건"
        date collected_at
    }
```

| 항목 | 설계 내용 | 요구사항 |
|---|---|---|
| 별칭 통합 | 검색·매칭은 `ingredients.standard_name`과 `ingredient_aliases.normalized_alias`를 함께 조회. 부분 검색을 위해 `pg_trgm` GIN 인덱스 사용 | FR-ING-02, FR-SRC-01 |
| 표기 이름 보존 | `raw_name`을 저장해 "어떤 성분이 어떤 이름으로 들어 있는지" 표시 | FR-REC-02 |
| 매칭 실패 처리 | `ingredient_id`가 NULL인 행이 관리자 화면의 미매칭 목록이 됨 | FR-ADM-03 |
| 데이터 부족 | 전성분이 불완전하면 `ingredient_status = INCOMPLETE`로 두고 궁합 대신 "데이터 부족" 표시 | FR-PRD-03 |
| 궁합 점수 입력값 | 피부 타입 적합성은 `product_skin_types`, 피부 고민 관련성은 `product_concern_tags`로 판단. 상품 정보에서 운영자가 태깅 | 기획서 5.2 |
| 가격 | 현재가와 갱신 시각만 저장하고 가격 이력은 MVP 범위에서 제외 | 기획서 6.2 |
| 적재 기준 | `products (brand_id, name)` 유니크. 데이터 적재를 다시 실행하면 같은 상품은 새로 만들지 않고 갱신 | NFR-LEG-02 |
| 상품별 출처 | `data_sources`는 출처 종류(예: 브랜드 공식몰), `products.source_url`은 실제로 정보를 가져온 상품 페이지 | FR-ADM-02 |

## 5. 리뷰·AI 분석

```mermaid
erDiagram
    products ||--o{ reviews : ""
    data_sources ||--o{ reviews : "출처"
    reviews ||--o{ review_analyses : "프롬프트 버전별"
    review_analyses ||--o{ review_analysis_topics : ""
    review_analyses ||--o{ review_analysis_concerns : ""
    skin_concerns ||--o{ review_analysis_concerns : ""
    products ||--o{ product_review_summaries : ""
    product_review_summaries ||--o{ review_summary_lines : "세 줄"
    review_summary_lines ||--o{ review_summary_evidences : "근거 문장"
    reviews ||--o{ review_summary_evidences : ""
    products ||--o{ product_review_stats : "집계 캐시"

    reviews {
        bigint id PK
        bigint product_id FK
        bigint data_source_id FK
        varchar external_id "출처 내 식별자"
        text content "원문"
        smallint rating
        varchar reviewer_skin_type "있을 때만"
        date written_at
        varchar analysis_status "PENDING | DONE | FAILED | EXCLUDED"
        timestamptz created_at
    }
    review_analyses {
        bigint id PK
        bigint review_id FK
        varchar prompt_version
        varchar model_name
        varchar sentiment "POSITIVE | NEUTRAL | NEGATIVE"
        varchar status "SUCCESS | FAILED"
        varchar error_message
        timestamptz analyzed_at
    }
    review_analysis_topics {
        bigint id PK
        bigint analysis_id FK
        varchar topic "MOISTURE | TEXTURE | SCENT | FEEL | PRICE | LASTING"
        varchar sentiment
        text evidence_sentence
    }
    review_analysis_concerns {
        bigint analysis_id PK,FK
        bigint concern_id PK,FK
        varchar sentiment
    }
    product_review_summaries {
        bigint id PK
        bigint product_id FK
        varchar prompt_version
        varchar model_name
        int analyzed_review_count
        date review_period_start
        date review_period_end
        varchar status "SUCCESS | FAILED"
        boolean is_current
        timestamptz analyzed_at
    }
    review_summary_lines {
        bigint id PK
        bigint summary_id FK
        smallint line_no "1~3"
        text content
    }
    review_summary_evidences {
        bigint id PK
        bigint summary_line_id FK
        bigint review_id FK
        text sentence "원문 문장"
    }
    product_review_stats {
        bigint product_id PK,FK
        varchar topic PK
        int positive_count
        int neutral_count
        int negative_count
        timestamptz updated_at
    }
```

| 항목 | 설계 내용 | 요구사항 |
|---|---|---|
| 중복 수집 방지 | `reviews (data_source_id, external_id)` 유니크 | FR-ADM-05 |
| 리뷰 등록 | 관리자 파일 일괄 등록(`POST /api/admin/reviews/import`, UTF-8 TSV, 최대 1만 행·5MB)으로만 넣는다. 상품은 브랜드+상품명으로 찾고, 한 행이라도 틀리면 아무것도 저장하지 않는다. 이미 등록된 리뷰(같은 출처의 같은 `external_id`)는 건너뛴다. 출처는 이름으로 찾거나 `source_type = FILE`로 만들며 새 출처는 이용 조건이 필수. 등록한 리뷰는 `analysis_status = PENDING` | FR-ADM-05, NFR-LEG-02 |
| 리뷰 목록 | 상품별 `written_at` 최신순(작성일 없으면 뒤), 출처 이름 표시, `reviewer_skin_type` 필터. 숨김 상품은 404 | FR-REV-01, FR-REV-08 |
| 중복 분석 방지 | `review_analyses (review_id, prompt_version)` 유니크 | FR-REV-07 |
| 개인정보 마스킹 | 원문은 그대로 보관하고 외부 AI 전송 시점에 마스킹. 이메일·링크·주민번호·전화번호·숫자 10개 이상의 번호·@아이디를 `[연락처]` 같은 표시로 바꾼다. 가린 뒤에도 숫자 10개 이상이 남거나 연락처를 남기는 문구(카톡 아이디, 오픈채팅 등)가 있으면 `analysis_status = EXCLUDED`. 사람 이름은 형식으로 찾을 수 없어 가리지 않는다. 근거 문장도 가린 본문에서 뽑으므로 화면에 개인정보가 나오지 않는다 | FR-REV-06 |
| 요약 근거 | 요약 문장마다 원문 리뷰 문장을 연결해 "근거 보기" 제공 | FR-REV-03 |
| 요약 조회 | `GET /api/products/{productId}/reviews/summary`(비회원 가능, 숨김 상품 404). 저장된 요약만 읽고 AI는 부르지 않는다. 요약이 없어도 200이고 `status`로 구분: 현재 요약이 있으면 `READY`(마지막 시도가 실패했어도 기존 요약, 근거마다 리뷰 작성일·출처와 분석 범위 포함), 실패 기록만 있으면 `UNAVAILABLE`("분석 불가"), 근거 문장 있는 분석 리뷰가 3건 미만이면 `NOT_ENOUGH_REVIEWS`, 그 밖엔 `PENDING` | FR-REV-03, FR-REV-04, FR-REV-05 |
| 분석 프롬프트 | `resources/prompts`의 리뷰별 분석(`review-v1`, 한 번에 최대 20건)과 세 줄 요약(`summary-v1`, 분석 리뷰 3~100건). 리뷰 본문은 `<review id>` 구분자 안의 데이터로만 다루게 하고, 버전마다 프롬프트 내용 해시를 고정해 파일만 고치면 실패한다 | FR-REV-02, FR-REV-03, FR-REV-07 |
| 응답 검사 | 정해진 JSON 구조와 코드 값(주제 6개·감성 3개·피부 고민 8개)을 통과한 것만 저장. 근거 문장은 보낸 본문(요약은 보낸 근거 문장)에 공백 차이 말고는 그대로 있어야 한다. 리뷰별 분석은 틀린 리뷰만 실패, 요약은 3문장·한 줄 60자 이내·문장마다 근거 1~3개가 아니거나 단정 표현(치료, 완치, 부작용 없음, 100% 등)이 있으면 전체 실패 | NFR-AI-01, NFR-AI-03 |
| 분석 범위 | 요약에 리뷰 수·기간·분석 시각을 저장 | FR-REV-04 |
| 분석 실행 | 대기 리뷰를 20건씩 마스킹→AI 호출→응답 검사→저장. 검사에 실패한 리뷰만 다시 보내고 첫 시도 포함 3번까지. 일시적 오류(429·5xx·연결 오류·시간 초과) 뒤에는 `app.ai.retry-delays`(기본 2초, 8초)만큼 기다렸다가 보내고, 서버가 Retry-After를 주면 더 긴 쪽(최대 60초). 검사 실패로 다시 보낼 때는 기다리지 않는다. 끝내 실패하면 `review_analyses.status = FAILED`(사유 기록)·`reviews.analysis_status = FAILED`. 실패 기록은 나중의 성공으로 덮지만 성공 기록은 덮지 않는다. AI를 쓸 수 없는 상태(꺼짐, 월 비용 상한, 인증 실패)거나, 한 묶음에서 응답을 한 번도 받지 못하고 AI 서비스 쪽 오류만 이어졌으면(장애) 리뷰를 `FAILED`로 남기지 않고 `PENDING`으로 둔다. 응답이 한 번이라도 왔거나 응답이 끊긴 경우는 내용 때문일 수 있어 `FAILED`. `model_name`은 실제로 답한 모델(거절 시 서버 fallback 모델) | FR-REV-05, FR-REV-07 |
| 요약 실행 | 상품의 최근 분석 리뷰(근거 문장 있는 것) 최대 100건, 3건 미만이면 만들지 않는다. 성공하면 새 요약이 `is_current`, 끝내 실패하면 `status = FAILED` 기록만 남기고 기존 현재 요약 유지. 실패한 요약은 주기 실행에서 새 리뷰가 분석될 때까지 다시 시도하지 않는다(같은 입력으로 비용 반복 방지). AI 서비스 장애로만 실패했으면 실패 기록을 남기지 않아 다음 실행에서 다시 시도한다 | FR-REV-03, FR-REV-04, FR-REV-05 |
| 실행 방식 | 사용자 요청 중에는 AI를 부르지 않는다. 주기 작업(`app.ai.analysis.cron`, 기본 매시 30분), 리뷰 파일 등록 커밋 직후, 관리자 요청이 실행을 요청만 하고, 실행은 AI 전용 스레드 1개에서 한다. 한 번에 하나만 돌아 같은 리뷰를 동시에 두 번 분석하지 않으며, 실행 중 들어온 요청은 건너뛴다(관리자 요청은 409). 한 번 실행은 대기 리뷰를 묶음으로 끝까지(최대 `max-batches-per-run`) 분석한 뒤, 마지막 요약 시도 이후 분석이 끝난 리뷰가 있는 상품만 요약한다. AI를 쓸 수 없거나 장애로 보이면 그 자리에서 멈춘다. 서버가 1대라 프로세스 안의 잠금으로 충분하고, 여러 대가 되면 DB 잠금으로 바꾼다 | FR-REV-02, NFR-PERF-04 |
| 분석 관리 | `POST /api/admin/reviews/analysis/run`(지금 실행), `POST .../retry-failed`(`FAILED` 리뷰를 `PENDING`으로 돌리고, 마지막 요약 시도가 실패한 상품도 요약을 다시 시도하며 실행. 응답은 `requeued`·`summariesRequeued`), 둘 다 202. `GET .../status`로 실행 중 여부·상태별 리뷰 수·마지막 실행 결과(메모리, 재시작하면 비어 있음) 확인 | FR-ADM-07 |
| AI 제공자 | `app.ai.provider`: `claude`(운영), `gemini`(로컬 품질 검수용 무료 등급, REST generateContent에 같은 JSON 스키마·프롬프트를 보냄), `disabled`(기본). Gemini 무료 등급은 입력이 구글 제품 개선·사람 검토에 쓰일 수 있어 실제 사용자 데이터가 오가는 운영에서는 쓰지 않는다. 오류 분류는 Claude와 같다: 429·5xx·시간 초과는 장애(오류 본문의 RetryInfo 대기 시간 반영), 키 오류·403은 사용 불가, 안전 필터 차단은 거절 | NFR-AI-02, NFR-PRIV-03 |
| AI 비용 | 호출마다 `ai_usage_logs`에 응답 모델·토큰·비용(설정의 모델별 단가, 모르는 모델은 가장 비싼 단가) 기록. 이번 달(Asia/Seoul) 합계가 `app.ai.monthly-budget-usd` 이상이면 호출하지 않는다 | FR-ADM-07, NFR-AI-04 |
| 피부 고민별 리뷰 경향 | `review_analysis_concerns`를 궁합 점수의 "리뷰 경향" 항목에 사용. 분석 리뷰 10건 미만이면 반영 비중을 낮춤 | FR-REC-08 |
| 집계 캐시 | 비교 화면의 주제별 경향은 `product_review_stats`에서 조회. 분석 실행마다 요약 전에, 마지막 집계 뒤 분석이 끝난 리뷰가 있는 상품만 다시 센다(AI를 부르지 않아 AI 사용 불가로 멈춘 실행에서도 한다). 지금 분석 프롬프트 버전으로 성공한 분석만, 주제·감성별 리뷰 수(한 리뷰가 여러 번 말해도 1건)로 세고 주제 6개를 0건까지 모두 넣는다 | FR-CMP-02, NFR-PERF-01 |

## 6. 추천·저장·비교

```mermaid
erDiagram
    rule_versions ||--o{ recommendations : ""
    users ||--o{ recommendations : ""
    recommendations ||--o{ recommendation_items : ""
    products ||--o{ recommendation_items : ""
    users ||--o{ recommendation_feedbacks : ""
    products ||--o{ recommendation_feedbacks : ""
    users ||--o{ bookmarks : ""
    products ||--o{ bookmarks : ""
    users ||--o{ compare_items : ""
    products ||--o{ compare_items : ""

    rule_versions {
        bigint id PK
        varchar version UK "v1.0"
        jsonb weights "고민 35, 타입 25, 선호 20, 가격 10, 리뷰 10"
        jsonb thresholds "배지 기준 점수"
        text change_note
        boolean is_active
        bigint created_by FK
        timestamptz created_at
    }
    recommendations {
        bigint id PK
        bigint user_id FK
        bigint rule_version_id FK
        bigint category_id FK "NULL이면 전체"
        jsonb profile_snapshot "계산에 쓴 프로필 (ProfileSnapshot)"
        int excluded_count "추천에서 제외한 수"
        jsonb exclusion_summary "제외 이유별 개수 (V15)"
        timestamptz created_at
    }
    recommendation_items {
        bigint id PK
        bigint recommendation_id FK
        bigint product_id FK
        smallint rank
        numeric total_score
        varchar badge "GOOD | CHECK | AVOID | NO_DATA"
        jsonb score_breakdown "항목별 점수와 근거 문구 (BreakdownSnapshot)"
    }
    recommendation_feedbacks {
        bigint user_id PK,FK
        bigint product_id PK,FK
        varchar feedback "INTERESTED | NOT_INTERESTED"
        bigint recommendation_item_id FK
        timestamptz created_at
    }
    bookmarks {
        bigint user_id PK,FK
        bigint product_id PK,FK
        timestamptz created_at
    }
    compare_items {
        bigint user_id PK,FK
        bigint product_id PK,FK
        timestamptz added_at
    }
```

| 항목 | 설계 내용 | 요구사항 |
|---|---|---|
| 재현성 | 같은 `profile_snapshot` + 같은 상품 데이터 + 같은 `rule_version`이면 같은 결과. 규칙 v1.0은 V14, 산식은 [scoring.md](scoring.md), 재현 확인은 `RecommendationReplayer` | FR-REC-07 |
| 보관 | 회원별 최근 10회분만 남기고 새 추천 저장 시 오래된 것 삭제. 동의 철회·탈퇴 시 즉시 삭제 | NFR-PRIV-04 |
| 근거 표시 | `score_breakdown`에 항목별 점수와 화면 문구 근거를 저장 | FR-REC-02 |
| 제외 안내 | `exclusion_summary`(이유별 개수)와 `excluded_count`(합계)로 "기피 성분이 포함된 제품 8개를 제외했어요" 등 표시. 제외 기준은 [scoring.md](scoring.md) 5장 | FR-REC-04 |
| 궁합 배지 | 피드·목록의 배지는 저장하지 않고 요청 시 계산 (프로필이 바뀌면 즉시 반영되어야 함). 성능 목표를 넘으면 캐시 검토. API는 [scoring.md](scoring.md) 8장 | FR-PRF-04, NFR-PERF-02 |
| 북마크 | `PUT /api/users/me/bookmarks/{productId}`(추가, 이미 있으면 그대로·저장 시각 유지, 없거나 숨긴 상품 404), `DELETE`(해제, 없어도 204), `GET /api/users/me/bookmarks`(최근 저장순, 숨긴 상품 제외, 상품 카드와 저장 시각). 상품 상세의 버튼 상태는 `GET .../bookmarks/status?productIds=`(1~50개, 물어본 상품 중 북마크한 것만 물어본 순서대로, 숨긴 상품 제외)로 묻는다. 피부 정보가 아니라 동의를 확인하지 않는다 | FR-SHR-01 |
| 비교 목록 | 회원만 저장. 비회원은 브라우저에 보관하고 로그인 시 이관. 최대 3개는 `users` 행을 잠그고 세어 동시 요청에도 넘지 않는다(넘으면 409 `COMPARE_LIMIT_EXCEEDED`). API는 `GET`·`PUT /{productId}`·`DELETE /{productId}` `/api/users/me/compare-items`(담은 순서대로, 이미 있으면 그대로). 카테고리가 달라도 담고 `mixedCategory`로 알린다. 담은 뒤 숨겨진 상품은 목록에서 빠지고 다음에 담을 때 지운다. 이관은 `POST .../merge`: 계정 목록을 먼저 두고 남은 자리만큼 비회원 목록 순서대로 채우며, 못 담은 상품은 `notAdded`로 돌려준다 | FR-CMP-01 |
| 비교 화면 | `GET /api/compare?productIds=1,2,3`(비회원 가능, 1~3개·중복 없이가 아니면 400). 보낸 순서대로 상품 카드(가격), 표시 순서대로의 전성분과 공통 성분 표시(`common`: 비교하는 모든 상품에 든 표준 성분, 매칭 전 성분은 아님), 리뷰 주제별 경향(`product_review_stats`, 집계 전이면 빈 목록). 없거나 숨긴 상품은 빼고 `unavailableProductIds`로 알린다. 로그인했고 동의·프로필이 있으면 상품마다 궁합 결과와 든 기피 성분(`avoided`)을 더하고, 아니면 `compatStatus`(`LOGIN_REQUIRED`·`CONSENT_REQUIRED`·`PROFILE_REQUIRED`)로 이유를 알린다 | FR-CMP-02 |

## 7. 트렌드

```mermaid
erDiagram
    products |o--o{ trend_keywords : ""
    ingredients |o--o{ trend_keywords : ""
    trend_keywords ||--o{ search_trend_data : "주간 검색량"
    trend_collection_batches ||--o{ search_trend_data : ""
    trend_snapshots ||--o{ trend_snapshot_items : ""
    products |o--o{ trend_snapshot_items : ""
    ingredients |o--o{ trend_snapshot_items : ""
    products ||--o{ trend_curations : ""

    trend_keywords {
        bigint id PK
        bigint product_id FK "둘 중 하나만"
        bigint ingredient_id FK "둘 중 하나만"
        varchar group_name
        text_array keywords "동의어 포함"
        text_array exclude_keywords
        boolean is_anchor "보정용 공통 기준 키워드"
        boolean is_active
        timestamptz updated_at
    }
    trend_collection_batches {
        bigint id PK
        date period_start
        date period_end
        int request_count
        varchar status "RUNNING | SUCCESS | PARTIAL | FAILED"
        text error_message
        timestamptz started_at
        timestamptz finished_at
    }
    search_trend_data {
        bigint id PK
        bigint trend_keyword_id FK
        bigint batch_id FK
        date week_start
        numeric raw_ratio "API 원본 상대값"
        numeric anchor_ratio "같은 요청의 기준 키워드 값"
        numeric normalized_value "보정값"
    }
    product_actions {
        bigint id PK
        uuid actor_key "users.actor_key, FK 없음"
        bigint product_id
        bigint ingredient_id
        varchar action_type "VIEW | BOOKMARK | COMPARE | SHARE"
        timestamptz occurred_at
    }
    trend_snapshots {
        bigint id PK
        varchar target_type "PRODUCT | INGREDIENT"
        date period_start
        date period_end
        varchar method_version
        jsonb weights "검색 70 / 서비스 30"
        timestamptz created_at
    }
    trend_snapshot_items {
        bigint id PK
        bigint snapshot_id FK
        bigint product_id FK
        bigint ingredient_id FK
        smallint rank
        numeric total_score
        numeric search_growth_rate
        numeric service_growth_rate
        smallint previous_rank
        varchar rank_change "UP | DOWN | NEW | SAME"
    }
    trend_curations {
        bigint id PK
        bigint product_id FK
        varchar reason
        varchar source_url "근거 링크"
        timestamptz start_at
        timestamptz end_at
        bigint created_by FK
    }
```

| 항목 | 설계 내용 | 요구사항 |
|---|---|---|
| 제품·성분 대상 | `product_id`와 `ingredient_id` 중 정확히 하나만 값을 갖도록 CHECK 제약 (다형 ID 대신 FK 무결성 유지). 보정용 기준 키워드(`is_anchor`)는 둘 다 비워 둠 | FR-TRD-05 |
| 상대값 보정 | 원본 `raw_ratio`와 같은 요청의 `anchor_ratio`를 함께 저장해, 보정 방식이 바뀌어도 다시 수집하지 않고 재계산. 수집 방법은 [trend.md](trend.md) 1장 | FR-TRD-06 |
| 수집 실패 | 배치 단위로 상태와 오류를 기록하고, 실패 시 직전 스냅샷을 그대로 노출 | FR-ADM-09, NFR-REL-03 |
| 중복 행동 1회 반영 | 집계 시 `(actor_key, 대상, action_type, 주)` 기준으로 중복 제거 | FR-TRD-03 |
| 행동 기록 | 회원이 새로 북마크(`BOOKMARK`)하거나 비교 목록에 담으면(로그인 시 옮기기 포함, `COMPARE`) 그 기능의 트랜잭션 안에서 남긴다. 해제·빼기는 남기지 않는다. 공유는 `POST /api/products/{productId}/share`(회원만, 204, 없거나 숨긴 상품 404)로 화면이 공유 버튼을 누를 때 불러 `SHARE`를 남긴다. 같은 사람·상품·행동은 같은 날(Asia/Seoul) 1건만 남겨 인기순(기록 수를 그대로 셈)을 담기·빼기 반복으로 올리지 못하게 한다. 비회원 행동과 `VIEW`는 아직 남기지 않는다 | FR-TRD-03, FR-SHR-02 |
| 행동 로그 보호 | `actor_key`에는 FK를 두지 않음. 계정이 삭제되면 누구의 행동인지 알 수 없게 됨 | NFR-PRIV-05 |
| 순위 근거 공개 | 스냅샷 항목에 신호별 증가율을 저장해 "검색량 32% 증가" 같은 근거를 표시. 산정 방식은 [trend.md](trend.md) 2장 | FR-TRD-04 |
| 운영자 선정 분리 | 큐레이션은 스냅샷과 별도 테이블로 두어 집계 순위와 섞이지 않게 함 | FR-TRD-04, FR-ADM-06 |
| 스냅샷 유일성 | `trend_snapshots (target_type, period_start)` 유니크 | FR-TRD-02 |

## 8. 운영

```mermaid
erDiagram
    ai_usage_logs {
        bigint id PK
        varchar job_type "REVIEW_ANALYSIS | SUMMARY"
        varchar model_name
        int input_tokens
        int output_tokens
        numeric cost_usd
        varchar status
        timestamptz created_at
    }
```

| 항목 | 설계 내용 | 요구사항 |
|---|---|---|
| 비용 상한 | 월별 `cost_usd` 합계가 상한을 넘으면 신규 분석 중단 | NFR-AI-04, FR-ADM-07 |

## 9. 주요 인덱스

| 테이블 | 인덱스 | 용도 |
|---|---|---|
| users | `unique (lower(email))` | 로그인, 중복 확인 |
| ingredients / ingredient_aliases | `gin (standard_name gin_trgm_ops)`, `gin (alias gin_trgm_ops)` | 성분 부분 검색, 자동완성 |
| products | `gin (name gin_trgm_ops)`, `(category_id, status)`, `(brand_id)` | 상품 검색, 카테고리 목록 |
| product_ingredients | `(ingredient_id)` | 성분별 포함 제품, 기피 성분 제외 |
| reviews | `(product_id, written_at desc)`, `unique (data_source_id, external_id)` | 리뷰 목록, 중복 방지 |
| review_analyses | `unique (review_id, prompt_version)` | 중복 분석 방지 |
| product_actions | `(product_id, occurred_at)`, `(ingredient_id, occurred_at)` | 주간 집계 |
| search_trend_data | `unique (trend_keyword_id, week_start, batch_id)` | 수집 중복 방지 |
| trend_snapshot_items | `(snapshot_id, rank)` | 랭킹 조회 |

## 10. 결정 사항과 남은 과제

**이번에 결정한 것**
- 가격 이력은 저장하지 않고 현재가만 관리 (기획서 6.2의 미정 항목)
- 피부 프로필 변경 이력은 저장하지 않고, 추천 시점의 프로필을 스냅샷으로 보존 (기획서 6.2의 미정 항목)
- 궁합 배지는 저장하지 않고 요청 시 계산
- 인증은 JWT Access Token + Refresh Token (ADR-004)
- 소셜 로그인은 백엔드가 직접 처리하는 Authorization Code + PKCE, 로그인 후에는 기존 JWT 쿠키를 그대로 사용 (ADR-005)
- 데이터 접근 기술: 대부분 CRUD와 연관관계 조회라 **JPA 유지** (ADR-002 재검토 조건 확인). 트렌드 집계와 리뷰 통계처럼 집계 중심 쿼리는 네이티브 SQL로 작성

**남은 과제**
- 만료·폐기된 `refresh_tokens` 정리 배치 (만료 후 30일 지난 행 삭제)
- `product_actions` 데이터가 커지면 월 단위 파티셔닝 검토
- ~~확정 후 Flyway 마이그레이션 작성~~ → V3(카탈로그) · V4(프로필) · V5(리뷰) · V6(추천) · V7(트렌드·운영)으로 작성 완료
