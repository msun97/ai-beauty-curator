#!/usr/bin/env bash
# 프론트 E2E 테스트(frontend/e2e)용 백엔드를 띄운다.
# - 평소 개발 서버(8090 ↔ 3100)와 겹치지 않게 8091에 띄우고, E2E 프론트(3200)만 허용한다
# - 로컬 DB(docker compose up -d)와 local 프로필을 쓴다
# - 요청 횟수 제한을 끈다: 테스트가 짧은 시간에 로그인·조회를 반복해도 429로 깨지지 않게
# - 메일은 로그로만 출력한다 (실제 발송 금지)
# 사용: ./backend/scripts/run-e2e.sh  →  다른 터미널에서 cd frontend && npm run test:e2e
set -euo pipefail
cd "$(dirname "$0")/.."

export SPRING_PROFILES_ACTIVE=local
export PORT="${E2E_API_PORT:-8091}"
export CORS_ALLOWED_ORIGINS="http://localhost:${E2E_WEB_PORT:-3200}"
export FRONTEND_BASE_URL="http://localhost:${E2E_WEB_PORT:-3200}"
export RATE_LIMIT_ENABLED=false
export MAIL_PROVIDER=log

exec ./mvnw spring-boot:run
