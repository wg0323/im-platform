#!/usr/bin/env bash
# 依赖：JDK 17（单文件源码运行）；WebSocket 基线不需要 k6。
# 前置：MySQL/Redis/MinIO、app1/app2、Nginx 已启动；db/seed.sql 已执行。
set -euo pipefail
CONNECTIONS="${1:-100}"
HOLD_SECONDS="${2:-25}"
INTERNAL_URL="${INTERNAL_URL:-http://127.0.0.1:18081}"
WS_URL="${WS_URL:-ws://127.0.0.1:8081/ws}"
INTERNAL_TOKEN="${INTERNAL_TOKEN:-dev-internal-token}"

java -Dws.url="$WS_URL" -Dinternal.url="$INTERNAL_URL" \
     -Dinternal.token="$INTERNAL_TOKEN" \
     "$(dirname "$0")/WsLoadClient.java" "$CONNECTIONS" "$HOLD_SECONDS"
