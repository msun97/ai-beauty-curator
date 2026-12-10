# pickly

> 요즘 뜨는 그 제품, 내 피부에도 맞을까?

지금 관심이 빠르게 늘고 있는 제품과 성분을 보여주고, 그것이 내 피부 타입과 고민에 맞는지, 왜 맞는지까지 알려주는 2030 여성을 위한 트렌드 × 개인화 뷰티 큐레이션 서비스입니다.

## 기술 스택

| 영역 | 기술 |
|---|---|
| Frontend | Next.js 16 (App Router), React 19, TypeScript, Tailwind CSS 4 |
| Backend | Java 21, Spring Boot 4.1, Spring Data JPA, Flyway, Maven |
| Database | PostgreSQL 17 (로컬: Docker, 운영: Neon) |
| Test | JUnit 5, Testcontainers (백엔드) / Vitest (프론트엔드) |

기술 선택 이유는 [`docs/decisions`](docs/decisions)의 ADR 문서에 정리했습니다.

## 프로젝트 구조

```
.
├── frontend/            # Next.js 앱
├── backend/             # Spring Boot API
├── docs/
│   ├── decisions/       # 기술 의사결정 기록(ADR)
│   └── ERD.md           # 데이터베이스 설계
└── docker-compose.yml   # 로컬 PostgreSQL
```

## 로컬 실행 방법

### 사전 준비
- Node.js 20 이상
- JDK 21 (`JAVA_HOME`이 JDK 21을 가리켜야 합니다)
- Docker Desktop

### 포트
| 구성 요소 | 포트 |
|---|---|
| Frontend | 3100 |
| Backend | 8090 |
| PostgreSQL (Docker) | 5433 |

### 1. 데이터베이스 실행
```bash
docker compose up -d
```

### 2. 백엔드 실행
```bash
cd backend
# Windows PowerShell: $env:SPRING_PROFILES_ACTIVE="local"; .\mvnw.cmd spring-boot:run
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```
- 헬스 체크: http://localhost:8090/actuator/health
- 실행 시 Flyway가 `src/main/resources/db/migration`의 마이그레이션을 자동으로 적용합니다.

### 3. 프론트엔드 실행
```bash
cd frontend
cp .env.example .env.local   # 처음 한 번
npm install
npm run dev
```
- http://localhost:3100 홈(트렌드 피드)에 순위나 "아직 이번 주 순위가 없어요"가 보이면 연결 완료입니다. "트렌드를 불러오지 못했어요"가 보이면 백엔드가 꺼져 있는지 확인합니다.
- 개발 서버는 `localhost`로 접속합니다. `127.0.0.1`로 열면 Next.js가 개발용 리소스를 막아 버튼 등이 동작하지 않습니다 (`allowedDevOrigins`).

## 테스트

```bash
# 백엔드 (Docker 실행 필요: Testcontainers가 테스트용 PostgreSQL을 띄웁니다)
cd backend && ./mvnw test

# 프론트엔드
cd frontend && npm run lint && npm test && npm run build
```

### Lighthouse 측정 (모바일 LCP 2.5초, 접근성)

```bash
cd frontend
# 배포 사이트 (Render 무료 서버가 잠들어 있으면 먼저 한 번 열어 깨운다)
node scripts/lighthouse.mjs https://ai-beauty-curator.vercel.app / /search /login /products/30
# 로컬은 개발 서버가 아니라 next build && next start로 띄운 뒤 잰다
node scripts/lighthouse.mjs http://localhost:3100 / /search --runs 3
# 로그인해야 보이는 화면: 쿠키를 환경 변수로 넘긴다 (명령줄 인수로 넘기지 않음)
LIGHTHOUSE_COOKIE="access_token=...; refresh_token=..." node scripts/lighthouse.mjs http://localhost:3100 /my /saved /recommend --runs 1
```
- Lighthouse 기본 모바일 설정(기기·느린 4G 흉내)으로 경로마다 N번(기본 3번) 재서 LCP 가운데 값을 씁니다. 기준(LCP 2500ms 이하, 실패한 접근성 항목 0개)을 못 넘은 경로가 있으면 종료 코드 1입니다.
- Git Bash에서는 `/`로 시작하는 인수가 Windows 경로로 바뀌므로 앞에 `MSYS_NO_PATHCONV=1`을 붙입니다.
- 다른 서버가 함께 돌고 있으면 로컬 측정은 수백 ms씩 흔들립니다. 작은 차이는 배포 사이트에서 확인합니다.

### 공유 미리보기 확인 (카카오톡·페이스북)

```bash
cd frontend
# 카카오·페이스북 수집기와 같은 User-Agent로 og 태그·미리보기 이미지를 검사한다 (실패하면 종료 코드 1)
MSYS_NO_PATHCONV=1 node scripts/check-share-preview.mjs https://ai-beauty-curator.vercel.app / /products/1 /ingredients/1
```
- 검사 항목: og:title·og:description·og:url·og:image가 있는지, og:url·og:image가 기준 주소(`SITE_URL`)의 전체 주소인지, og:url과 canonical이 같은지, 이미지가 200×200 이상·5MB 이하이고 선언한 크기와 같은지, 8초 안에 오는지.
- 실제 카드 모양과 캐시는 공유 디버거에서 봅니다 (각 서비스 로그인 필요). 미리보기를 고친 뒤 이미 공유된 링크는 예전 카드가 남아 있으니 디버거에서 캐시를 지웁니다.
  - 카카오: [카카오 개발자 공유 디버거](https://developers.kakao.com/tool/debugger/sharing)에 링크 입력 → 캐시 초기화
  - 페이스북: [Meta 공유 디버거](https://developers.facebook.com/tools/debug/)에 링크 입력 → 다시 스크랩
- 운영 `SITE_URL`은 Vercel 프로젝트 환경 변수(Production)에 있습니다. 바꾼 값은 다음 배포부터 반영됩니다.

## 환경 변수

| 변수 | 위치 | 설명 | 기본값 (로컬) |
|---|---|---|---|
| `DB_URL` | backend | JDBC 연결 주소 (운영 필수) | local 프로필은 `jdbc:postgresql://localhost:5433/aibeauty` |
| `DB_USERNAME` / `DB_PASSWORD` | backend | DB 계정 (운영 필수) | local 프로필은 `aibeauty` / `aibeauty` |
| `PORT` | backend | 서버 포트 | `8090` |
| `CORS_ALLOWED_ORIGINS` | backend | 허용할 프론트엔드 주소 (쉼표 구분) | `http://localhost:3100` |
| `SPRING_PROFILES_ACTIVE` | backend | 실행 프로필 | `local` |
| `JWT_SECRET` | backend | Access Token 서명 키 (32바이트 이상, 운영 필수) | local 프로필에 개발용 값 |
| `LOGIN_EMAIL_KEY_SECRET` | backend | 로그인 실패 기록의 이메일 HMAC 키 (32바이트 이상, 운영 필수, JWT 키와 다른 값) | local 프로필에 개발용 값 |
| `AUTH_COOKIE_SECURE` | backend | 인증 쿠키 Secure 속성 | `true` (local 프로필은 `false`) |
| `FRONTEND_BASE_URL` | backend | 비밀번호 재설정 링크·구글 로그인 후 돌아갈 프론트엔드 주소 | `http://localhost:3100` |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | backend | 구글 로그인 OAuth 클라이언트(웹 애플리케이션). 비우면 구글 로그인을 끔 | 없음 |
| `GOOGLE_REDIRECT_URI` | backend | Google Cloud Console에 등록한 승인된 리디렉션 URI. 프론트 도메인의 `/api/auth/oauth/google/callback` | `${FRONTEND_BASE_URL}/api/auth/oauth/google/callback` |
| `MAIL_PROVIDER` | backend | 메일 발송 방식 (`log`: 링크·인증 코드를 로그로 출력(로컬 전용), `smtp`: Gmail SMTP로 발송, `brevo`: Brevo HTTP API로 발송 — Render 무료 인스턴스는 SMTP 포트를 막으므로 운영은 `brevo`) | local 프로필은 `log` |
| `BREVO_API_KEY` | backend | Brevo API 키 (`brevo`일 때 필수) | 없음 |
| `MAIL_FROM` | backend | 보내는 주소. `brevo`면 Brevo에서 인증한 발신자 주소여야 함 | `MAIL_USERNAME` |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | backend | SMTP 계정 (`smtp`일 때 필수). Gmail은 계정 주소와 **앱 비밀번호**(2단계 인증 필요) | 없음 |
| `MAIL_HOST` / `MAIL_PORT` | backend | SMTP 서버 | `smtp.gmail.com` / `587` |
| `RATE_LIMIT_RELAY_SECRET` | backend, frontend | 요청 횟수 제한용 중계 비밀값 (32자 이상, **백엔드와 프론트에 같은 값**). 프론트 서버가 로그인·가입 요청에 사용자 IP와 이 값을 붙여 넘기고, 백엔드는 값이 맞을 때만 그 IP로 횟수를 셈. 비우면 끔 (운영에서 비우면 모든 사용자가 Vercel 서버 IP로 묶여 함께 제한됨) | 없음 |
| `RATE_LIMIT_TRUSTED_PROXIES` | backend | 프론트를 거치지 않은 요청(백엔드 주소 직접 호출)에서 IP를 고를 때 믿을 앞단 프록시 수. Render는 `1` (앞단이 받은 상대의 주소를 `X-Forwarded-For` 끝에 붙임). 크게 잡으면 꾸민 헤더로 제한을 피해 갈 수 있음 | `0` |
| `RATE_LIMIT_ENABLED` | backend | 요청 횟수 제한 켜기/끄기 (장애 시 비상용) | `true` |
| `NAVER_CLIENT_ID` / `NAVER_CLIENT_SECRET` | backend | 네이버 데이터랩 검색어 트렌드 API 키 (주 1회 외부 관심도 수집). 비우면 수집을 건너뜀 | 없음 |
| `AI_PROVIDER` | backend | 리뷰 분석 AI 호출 (`claude`: 실제 호출, `disabled`: 호출 안 함). 꺼져 있어도 다른 기능은 정상 동작 | `disabled` |
| `ANTHROPIC_API_KEY` | backend | Claude API 키 (`AI_PROVIDER=claude`일 때 필수) | 없음 |
| `AI_MODEL` | backend | 리뷰 분석 모델 ID | `claude-opus-5-5` |
| `AI_MONTHLY_BUDGET_USD` | backend | 월 AI 호출 비용 상한(USD). 넘으면 새 분석을 멈춤 | `20` |
| `API_BASE_URL` | frontend | 백엔드 주소 (서버 컴포넌트 호출, `/api/**` 프록시 대상) | `http://localhost:8090` |
| `SITE_URL` | frontend | 사이트 주소. 공유 미리보기(og:image·og:url)를 전체 주소로 만들 때 기준. **운영은 Vercel Production 환경 변수에 `https://ai-beauty-curator.vercel.app`으로 설정됨**, 미리 만들어 두는 페이지(홈·검색 등)에 쓰이도록 빌드 때도 설정 (없으면 Vercel 주소 → 로컬 주소) | `http://localhost:3100` |

운영 환경의 비밀 정보는 코드 저장소에 넣지 않고 배포 플랫폼의 환경 변수로 설정합니다.
