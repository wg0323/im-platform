import http from 'k6/http';
import crypto from 'k6/crypto';
import { check } from 'k6';

export const options = {
  scenarios: {
    send_messages: { executor: 'constant-vus', vus: 10, duration: '10s' },
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';
const INTERNAL_URL = __ENV.INTERNAL_URL || 'http://127.0.0.1:18081';
const INTERNAL_TOKEN = __ENV.INTERNAL_TOKEN || 'dev-internal-token';
const RUN_ID = Date.now();

function internalHeaders(idempotencyKey, body) {
  const raw = JSON.stringify(body);
  const digest = crypto.sha256(raw, 'base64');
  return {
    'Content-Type': 'application/json',
    'X-Internal-Token': INTERNAL_TOKEN,
    'Idempotency-Key': idempotencyKey,
    'Content-Digest': `sha-256=:${digest}:`,
  };
}

function upsertUser(externalUserId, nickname) {
  const body = { externalUserId, nickname, avatarUrl: null };
  const res = http.post(`${INTERNAL_URL}/internal/users:upsert`, JSON.stringify(body), {
    headers: internalHeaders(`perf-upsert-${externalUserId}-${RUN_ID}`, body),
  });
  return res.json('data.imUserId');
}

function issueToken(externalUserId, deviceId) {
  const res = http.post(`${INTERNAL_URL}/internal/auth/token`, JSON.stringify({
    externalUserId,
    clientType: 'android',
    deviceId,
  }), { headers: { 'Content-Type': 'application/json', 'X-Internal-Token': INTERNAL_TOKEN } });
  return res.json('data.accessToken');
}

function postIdempotent(path, payload, token, key) {
  const raw = JSON.stringify(payload);
  const digest = crypto.sha256(raw, 'base64');
  return http.post(`${BASE_URL}${path}`, raw, {
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
      'Idempotency-Key': key,
      'Content-Digest': `sha-256=:${digest}:`,
    },
  });
}

export function setup() {
  const aliceExt = `perf-alice-${RUN_ID}`;
  const bobExt = `perf-bob-${RUN_ID}`;
  const aliceId = upsertUser(aliceExt, 'Perf Alice');
  const bobId = upsertUser(bobExt, 'Perf Bob');
  const friendBody = { from: aliceExt, to: bobExt };
  http.put(`${INTERNAL_URL}/internal/friends`, JSON.stringify(friendBody), {
    headers: internalHeaders(`perf-friend-${RUN_ID}`, friendBody),
  });
  const aliceToken = issueToken(aliceExt, `msg-alice-${RUN_ID}`);
  const singleBody = { userId: bobId };
  const convRes = postIdempotent('/api/conversations/single', singleBody, aliceToken, `perf-single-${RUN_ID}`);
  const conversationId = convRes.json('data.id');
  if (!conversationId) {
    throw new Error(`create conversation failed: ${convRes.body} (bobId=${bobId}, aliceId=${aliceId})`);
  }
  return { aliceToken, conversationId };
}

export default function (data) {
  const clientMsgId = `perf-${RUN_ID}-${__VU}-${__ITER}`;
  const payload = {
    conversationId: data.conversationId,
    type: 1,
    content: '{"text":"perf message"}',
    clientMsgId,
  };
  const key = `perf-msg-${RUN_ID}-${__VU}-${__ITER}`;
  const res = postIdempotent('/api/messages', payload, data.aliceToken, key);
  check(res, { 'send message 200': (r) => r.status === 200 });
}
