import assert from 'node:assert/strict';

const frontend = 'http://127.0.0.1:3000';
const gateway = 'http://127.0.0.1:8080';

function request(url, options) {
  return fetch(url, { signal: AbortSignal.timeout(10_000), ...options });
}

const page = await request(frontend);
assert.equal(page.status, 200, 'The React shell must load');
assert.match(page.headers.get('content-security-policy') || '', /frame-ancestors 'none'/);
assert.equal(page.headers.get('x-content-type-options'), 'nosniff');
assert.equal(page.headers.get('referrer-policy'), 'no-referrer');
assert.match(await page.text(), /<title>AUREON AI<\/title>/);

for (const origin of [gateway, frontend]) {
  const response = await request(`${origin}/api/v1/health`);
  assert.equal(response.status, 200, `${origin} must reach Core`);
  assert.deepEqual(await response.json(), { status: 'UP' });
}

const publicActuator = await request(`${gateway}/actuator/health`);
assert.equal(publicActuator.status, 404, 'Gateway Actuator must stay private');

const invalidMethod = await request(`${gateway}/api/v1/health`, { method: 'POST' });
assert.equal(invalidMethod.status, 404, 'The gateway must route only GET for health');

console.log('React shell, direct and same-origin Core health, and gateway route restrictions passed.');
