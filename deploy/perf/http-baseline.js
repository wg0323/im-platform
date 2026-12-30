import http from 'k6/http';
import crypto from 'k6/crypto';
import { check } from 'k6';

http.setResponseCallback(http.expectedStatuses(200, 401));

export const options = {
  scenarios: {
    read_baseline: { executor: 'constant-vus', vus: 20, duration: '8s' },
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';
const INTERNAL_URL = __ENV.INTERNAL_URL || 'http://127.0.0.1:18081';
const INTERNAL_TOKEN = __ENV.INTERNAL_TOKEN || 'dev-internal-token';
const EXTERNAL_USER = __ENV.EXTERNAL_USER || 'seed-user-a';

function internalHeaders(body) {
  const raw = JSON.stringify(body);
  const digest = crypto.sha256(raw, 'base64');
  return {
    'Content-Type': 'application/json',
    'X-Internal-Token': INTERNAL_TOKEN,
    'Idempotency-Key': `http-baseline-${EXTERNAL_USER}-${Date.now()}`,
    'Content-Digest': `sha-256=:${digest}:`,
  };
}

export function setup() {
  const upsertBody = { externalUserId: EXTERNAL_USER, nickname: 'Perf User', avatarUrl: null };
  http.post(`${INTERNAL_URL}/internal/users:upsert`, JSON.stringify(upsertBody), {
    headers: internalHeaders(upsertBody),
  });
  const tokenRes = http.post(`${INTERNAL_URL}/internal/auth/token`, JSON.stringify({
    externalUserId: EXTERNAL_USER,
    clientType: 'android',
    deviceId: 'perf-http-1',
  }), { headers: { 'Content-Type': 'application/json', 'X-Internal-Token': INTERNAL_TOKEN } });
  const token = tokenRes.json('data.accessToken');
  if (!token) {
    throw new Error(`issueToken failed: ${tokenRes.body}`);
  }
  return { token };
}

export default function (data) {
  const authHeaders = { Authorization: `Bearer ${data.token}` };
  const me = http.get(`${BASE_URL}/api/users/me`, { headers: authHeaders, tags: { name: 'users_me' } });
  check(me, { 'users/me returns 200': (r) => r.status === 200 });
  const conversations = http.get(`${BASE_URL}/api/conversations`, {
    headers: authHeaders,
    tags: { name: 'conversations' },
  });
  check(conversations, { 'conversations returns 200': (r) => r.status === 200 });
}
