import http from 'k6/http';
import ws from 'k6/ws';
import { check, sleep } from 'k6';

export const options = {
  vus: Number(__ENV.WS_CONNECTIONS || 100),
  duration: __ENV.DURATION || '25s',
};

const WS_URL = __ENV.WS_URL || 'ws://127.0.0.1:8081/ws';
const INTERNAL_URL = __ENV.INTERNAL_URL || 'http://127.0.0.1:18081';
const INTERNAL_TOKEN = __ENV.INTERNAL_TOKEN || 'dev-internal-token';
const EXTERNAL_USER = __ENV.EXTERNAL_USER || 'seed-user-a';

export function setup() {
  const connections = Number(__ENV.WS_CONNECTIONS || 100);
  const tokens = [];
  for (let i = 0; i < connections; i++) {
    const res = http.post(`${INTERNAL_URL}/internal/auth/token`, JSON.stringify({
      externalUserId: EXTERNAL_USER,
      clientType: 'android',
      deviceId: `perf-ws-${i}`,
    }), { headers: { 'Content-Type': 'application/json', 'X-Internal-Token': INTERNAL_TOKEN } });
    const token = res.json('data.accessToken');
    if (!token) {
      throw new Error(`issueToken failed for connection ${i}: ${res.body}`);
    }
    tokens.push(token);
  }
  return { tokens };
}

export default function (data) {
  const token = data.tokens[(__VU - 1) % data.tokens.length];
  const res = ws.connect(WS_URL, { headers: { Authorization: `Bearer ${token}` } }, (socket) => {
    socket.on('open', () => socket.setInterval(() => socket.send('{"type":"ping"}'), 5000));
    socket.on('message', (msg) => {
      if (msg.includes('"ready"')) {
        check(true, { 'received ready': () => true });
      }
    });
    socket.on('error', (e) => {
      check(false, { 'ws error': () => false });
      console.error(e.error());
    });
    socket.setTimeout(() => socket.close(), Number(__ENV.DURATION_MS || 25000));
  });
  check(res && res.status === 101, { 'ws upgrade 101': () => Boolean(res) && res.status === 101 });
  sleep(1);
}
