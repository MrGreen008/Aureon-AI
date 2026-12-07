import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';

const gateway = 'http://127.0.0.1:8080';
const frontend = 'http://127.0.0.1:3000';
const root = '/api/v1/auth';
const email = `smoke-${randomUUID()}@example.test`;
const password = `Local smoke ${randomUUID()}`;

function call(origin, path, options = {}) {
  return fetch(`${origin}${path}`, { signal: AbortSignal.timeout(15_000), ...options });
}

function post(origin, path, body) {
  return call(origin, path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
}

const invalid = await post(gateway, `${root}/signup`, { email, password: 'é'.repeat(37) });
assert.equal(invalid.status, 400, 'The password must fit BCrypt’s UTF-8 limit');
assert.equal((await invalid.json()).code, 'invalid_password');

const malformed = await post(gateway, `${root}/signup`, { email });
assert.equal(malformed.status, 400);
assert.equal((await malformed.json()).code, 'invalid_request');

const signups = await Promise.all([
  post(gateway, `${root}/signup`, { email: email.toUpperCase(), password }),
  post(gateway, `${root}/signup`, { email, password }),
]);
assert.deepEqual(signups.map(response => response.status).sort(), [201, 409]);
const account = await signups.find(response => response.status === 201).json();
assert.equal(account.email, email);
assert.deepEqual(Object.keys(account).sort(), ['email', 'id']);
assert.equal((await signups.find(response => response.status === 409).json()).code, 'email_unavailable');

for (const credentials of [
  { email, password: 'A different valid password' },
  { email: `unknown-${email}`, password },
]) {
  const failure = await post(gateway, `${root}/login`, credentials);
  assert.equal(failure.status, 401);
  assert.equal((await failure.json()).code, 'invalid_credentials');
}

const login = await post(frontend, `${root}/login`, { email, password });
assert.equal(login.status, 200, 'The frontend origin must proxy login');
assert.ok(login.headers.get('cache-control')?.includes('no-store'));
const token = await login.json();
assert.equal(token.tokenType, 'Bearer');
assert.equal(token.expiresIn, 900);
assert.ok(typeof token.accessToken === 'string' && token.accessToken.length > 0);

for (const origin of [gateway, frontend]) {
  const profile = await call(origin, `${root}/me`, { headers: { Authorization: `Bearer ${token.accessToken}` } });
  assert.equal(profile.status, 200);
  assert.deepEqual(await profile.json(), account);
  assert.equal((await call(origin, `${root}/me`)).status, 401);
  assert.equal((await call(origin, '/internal/v1/identity/jwks')).status, 404);
}

const rejected = await call(gateway, `${root}/me`, { headers: { Authorization: 'Bearer invalid-token' } });
assert.equal(rejected.status, 401);

const oversized = await post(gateway, `${root}/signup`, { email, password: 'a'.repeat(17_000) });
assert.equal(oversized.status, 413);

console.log('Signup, duplicate handling, login, token validation, internal key-route isolation, and profile checks passed.');
