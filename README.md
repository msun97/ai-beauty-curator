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
| E2E 테스트용 Frontend / Backend | 3200 / 8091 |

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

### E2E 테스트 (Playwright)

핵심 사용자 시나리오(공유 링크 → 궁합 → 저장, 성분 검색 → 비교, 기피 성분 → 추천 제외, 보호 화면 로그인)를 실제 브라우저(모바일 뷰포트)로 확인합니다.
평소 개발 서버와 겹치지 않게 E2E 전용 포트(프론트 3200, 백엔드 8091)를 씁니다.

```bash
docker compose up -d                      # 로컬 DB (수집한 제품 데이터가 있어야 합니다)
./backend/scripts/run-e2e.sh              # E2E용 백엔드: 요청 횟수 제한 끔, 메일은 로그로만
cd frontend && npx playwright install chromium   # 처음 한 번
npm run test:e2e                          # 프론트(3200)는 자동으로 띄웁니다
```

- 테스트 계정은 `E2E_EMAIL` / `E2E_PASSWORD` 환경 변수, 없으면 `backend/.env.local`의 `LOCAL_ADMIN_*`를 씁니다.
- 테스트가 바꾼 계정 상태(저장, 비교 목록, 기피 성분)는 테스트가 끝나면 되돌립니다.
- 트렌드 순위 테스트는 주간 집계가 아직 없는 DB에서는 건너뜁니다.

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
| `MAIL_PROVIDER` | backend | 메일 발송 방식 (`log`: 링크·인증 코드를 로그로 출력(로컬 전용), `smtp`: 실제 발송) | local 프로필은 `log` |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | backend | SMTP 계정 (`smtp`일 때 필수). Gmail은 계정 주소와 **앱 비밀번호**(2단계 인증 필요) | 없음 |
| `MAIL_HOST` / `MAIL_PORT` | backend | SMTP 서버 | `smtp.gmail.com` / `587` |
| `RATE_LIMIT_TRUSTED_PROXIES` | backend | 요청 횟수 제한에서 IP를 고를 때 믿을 앞단 프록시 수. **배포 구조에 맞게 꼭 설정** (0이면 모든 사용자가 프록시 IP 하나로 묶여 함께 제한됨) | `0` |
| `RATE_LIMIT_ENABLED` | backend | 요청 횟수 제한 켜기/끄기 (장애 시 비상용) | `true` |
| `NAVER_CLIENT_ID` / `NAVER_CLIENT_SECRET` | backend | 네이버 데이터랩 검색어 트렌드 API 키 (주 1회 외부 관심도 수집). 비우면 수집을 건너뜀 | 없음 |
| `AI_PROVIDER` | backend | 리뷰 분석 AI 호출 (`claude`: 실제 호출, `disabled`: 호출 안 함). 꺼져 있어도 다른 기능은 정상 동작 | `disabled` |
| `ANTHROPIC_API_KEY` | backend | Claude API 키 (`AI_PROVIDER=claude`일 때 필수) | 없음 |
| `AI_MODEL` | backend | 리뷰 분석 모델 ID | `claude-opus-5-5` |
| `AI_MONTHLY_BUDGET_USD` | backend | 월 AI 호출 비용 상한(USD). 넘으면 새 분석을 멈춤 | `20` |
| `API_BASE_URL` | frontend | 백엔드 주소 (서버 컴포넌트 호출, `/api/**` 프록시 대상) | `http://localhost:8090` |
| `SITE_URL` | frontend | 사이트 주소. 공유 미리보기(og:image·og:url)를 전체 주소로 만들 때 기준. **배포 때 실제 주소로 설정**, 미리 만들어 두는 페이지(홈·검색 등)에 쓰이도록 빌드 때도 설정 (없으면 Vercel 주소 → 로컬 주소) | `http://localhost:3100` |

운영 환경의 비밀 정보는 코드 저장소에 넣지 않고 배포 플랫폼의 환경 변수로 설정합니다.
