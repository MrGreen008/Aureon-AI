import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { setTimeout as wait } from 'node:timers/promises';
import { textPdf } from './document-fixtures.mjs';

const base = 'http://127.0.0.1:3000/api/v1';

function call(path, { method = 'GET', token, data, key, form } = {}) {
  const headers = {};
  if (token) headers.Authorization = 'Bearer ' + token;
  if (key) headers['Idempotency-Key'] = key;
  if (data !== undefined) headers['Content-Type'] = 'application/json';
  return fetch(base + path, { method, headers, body: form || (data === undefined ? undefined : JSON.stringify(data)),
    signal: AbortSignal.timeout(30_000) });
}

async function expected(promise, status, title) {
  const response = await promise;
  const raw = await response.text();
  assert.equal(response.status, status, title + ': ' + raw.slice(0, 300));
  return raw ? JSON.parse(raw) : undefined;
}

async function account() {
  const data = { email: 'workspace-' + randomUUID() + '@example.test', password: 'Local workspace ' + randomUUID() };
  await expected(call('/auth/signup', { method: 'POST', data }), 201, 'signup');
  const login = await expected(call('/auth/login', { method: 'POST', data }), 200, 'login');
  return login.accessToken;
}

function pdfForm(name, lines) {
  const form = new FormData();
  form.set('file', new Blob([textPdf(lines)], { type: 'application/pdf' }), name);
  return form;
}

async function upload(token, name, lines) {
  return expected(call('/documents', { method: 'POST', token, form: pdfForm(name, lines) }), 201, 'upload');
}

const token = await account();
const other = await account();
async function run(data, key = randomUUID(), status = 'succeeded') {
  const accepted = await expected(call('/requests', { method: 'POST', token, data, key }), 202, 'submit');
  for (let attempt = 0; attempt < 75; attempt++) {
    const workflow = await expected(call('/requests/' + accepted.id, { token }), 200, 'poll');
    if (!['queued', 'running'].includes(workflow.status)) {
      assert.equal(workflow.status, status, JSON.stringify(workflow.steps));
      return workflow;
    }
    await wait(350);
  }
  throw new Error('Workflow did not reach a terminal state');
}

const document = await upload(token, 'offer.pdf', ['Employer: Example Works', 'Salary: INR 45000', 'Upfront processing fee: INR 2000']);
const key = randomUUID();
const offerInput = { text: 'मला नोकरीच्या ऑफरसाठी आगाऊ पैसे मागितले. हे योग्य आहे का?', documentIds: [document.id] };
const offer = await run(offerInput, key);
assert.equal(offer.result.language, 'mr');
assert.match(offer.result.summary, /[\u0900-\u097F]/);
assert.equal(offer.result.fraud.risk, 'high');
assert.equal(offer.result.fraud.indicators[0].reference.documentId, document.id);
assert.deepEqual(new Set(offer.steps.map(step => step.service)), new Set(['accessai', 'paperpilot', 'scamshield', 'lifebridge']));
assert.ok(offer.result.resolution.sources.some(source => source.url === 'https://cybercrime.gov.in/'));
assert.equal((await expected(call('/requests', { method: 'POST', token, data: offerInput, key }), 202, 'idempotent replay')).id, offer.id);
await expected(call('/requests', { method: 'POST', token, data: { ...offerInput, text: 'different' }, key }), 409, 'idempotency conflict');

const invoice = await upload(token, 'invoice.pdf', ['Invoice date: 12/01/2026', 'Total: INR 899']);
const rejection = await upload(token, 'refund.pdf', ['Refund rejected: return window expired']);
const refund = await run({ text: 'Please help with a denied refund.', documentIds: [invoice.id, rejection.id], preferredLanguage: 'hi' });
assert.equal(refund.result.language, 'hi');
assert.equal(refund.result.documents.length, 2);
assert.match(refund.result.resolution.draft.subject, /refund/i);
assert.ok(refund.result.resolution.sources[0].url.startsWith('https://consumerhelpline.gov.in/'));
assert.ok(refund.result.resolution.steps.every(step => step.sourceIds.every(id => refund.result.resolution.sources.some(source => source.id === id))));

const lease = await upload(token, 'lease.pdf', ['Monthly rent: INR 15000', 'Deposit: INR 25000', 'Notice period: 30 days', 'Termination requires written notice.']);
const rental = await run({ text: 'Review this rental agreement.', documentIds: [lease.id] });
assert.equal(rental.result.intent, 'rent');
assert.ok(rental.result.documents[0].checklist.length >= 3);
assert.ok(!rental.result.fraud);
const noFee = await run({ text: 'This job offer says no upfront fee is required. Could you review it?' });
assert.equal(noFee.result.fraud.risk, 'indeterminate');
assert.ok(noFee.result.fraud.indicators.every(item => item.code !== 'upfront_payment'));

await expected(call('/documents/' + invoice.id, { token: other }), 404, 'account isolation for evidence');
await expected(call('/documents/' + invoice.id, { token: other, method: 'DELETE' }), 404, 'account isolation for evidence deletion');
await expected(call('/requests/' + refund.id, { token: other }), 404, 'account isolation for history');
await expected(call('/requests', { method: 'POST', token: other, key: randomUUID(), data: { documentIds: [invoice.id] } }), 404, 'cannot attach other account evidence');
await expected(call('/requests', { method: 'POST', token, key: randomUUID(), data: { documentIds: [lease.id, lease.id] } }), 400, 'duplicate evidence rejection');
const invalidForm = new FormData();
invalidForm.set('file', new Blob(['not a PDF'], { type: 'application/pdf' }), 'invalid.pdf');
await expected(call('/documents', { method: 'POST', token, form: invalidForm }), 415, 'upload content validation');

const caseKey = randomUUID();
const caseData = { title: 'Example refund case', sourceRequestId: refund.id };
const saved = await expected(call('/cases', { method: 'POST', token, key: caseKey, data: caseData }), 201, 'save case');
assert.deepEqual(saved.documentIds, [invoice.id, rejection.id]);
assert.ok(saved.actions.length > 0);
assert.equal((await expected(call('/requests?caseId=' + saved.id, { token }), 200, 'case workflow history')).items[0].id, refund.id);
assert.equal((await expected(call('/cases', { method: 'POST', token, key: caseKey, data: caseData }), 201, 'case replay')).id, saved.id);
await expected(call('/cases', { method: 'POST', token, key: randomUUID(), data: caseData }), 409, 'workflow belongs to one case');
await expected(call('/cases/' + saved.id, { token: other }), 404, 'account isolation for cases');
const update = { revision: saved.revision, status: 'in_progress', action: { id: saved.actions[0].id, completed: true } };
const changed = await expected(call('/cases/' + saved.id, { method: 'PATCH', token, data: update }), 200, 'complete case action');
assert.equal(changed.revision, saved.revision + 1);
assert.equal(changed.status, 'in_progress');
assert.ok(changed.actions[0].completed && changed.actions[0].completedAt);
await expected(call('/cases/' + saved.id, { method: 'PATCH', token, data: update }), 409, 'stale revision');

const page = await expected(call('/requests?limit=1', { token }), 200, 'workflow cursor');
assert.equal(page.items.length, 1);
assert.ok(page.nextCursor);
const next = await expected(call('/requests?limit=1&cursor=' + encodeURIComponent(page.nextCursor), { token }), 200, 'workflow pagination');
assert.notEqual(next.items[0].id, page.items[0].id);
await expected(call('/requests?cursor=' + encodeURIComponent(page.nextCursor), { token: other }), 400, 'cursor account scope');
await expected(call('/documents/' + rejection.id, { method: 'DELETE', token }), 202, 'delete evidence');
await expected(call('/documents/' + rejection.id, { token }), 404, 'deleted evidence unavailable');
await expected(call('/requests/' + refund.id, { token }), 404, 'dependent result unavailable');
assert.deepEqual((await expected(call('/cases/' + saved.id, { token }), 200, 'case after evidence deletion')).actions, []);
await expected(call('/cases/' + saved.id, { method: 'DELETE', token }), 202, 'delete case');
await expected(call('/cases/' + saved.id, { token }), 404, 'deleted case unavailable');
await expected(call('/documents/' + invoice.id, { token }), 200, 'keep separately uploaded evidence');
const rentalCase = await expected(call('/cases', { method: 'POST', token, key: randomUUID(),
  data: { title: 'Rental follow-up', sourceRequestId: rental.id } }), 201, 'save rental case');
assert.ok(rentalCase.actions.length >= 3);
await expected(call('/cases/' + rentalCase.id, { method: 'DELETE', token }), 202, 'remove case and its workflow');
await expected(call('/requests/' + rental.id, { token }), 404, 'linked workflow was removed');
await expected(call('/documents/' + lease.id, { token }), 200, 'independent rental evidence survives removal');
const library = await expected(call('/documents', { token }), 200, 'evidence library');
assert.ok(library.items.some(item => item.id === invoice.id) && library.items.every(item => item.id !== rejection.id));

const concurrentKey = randomUUID();
const standaloneCase = { title: 'Track follow-up', documentIds: [invoice.id] };
const [firstSave, retrySave] = await Promise.all([1, 2].map(() => expected(
  call('/cases', { method: 'POST', token, key: concurrentKey, data: standaloneCase }), 201, 'concurrent case retry')));
assert.equal(firstSave.id, retrySave.id);
await expected(call('/cases/' + firstSave.id, { method: 'PATCH', token: other, data: { revision: 1, title: 'Unauthorized update' } }), 404, 'case update ownership');
await expected(call('/cases/' + firstSave.id, { method: 'DELETE', token: other }), 404, 'case deletion ownership');
const attached = await run({ text: 'Please review the refund.', caseId: firstSave.id });
assert.equal(attached.caseId, firstSave.id);
assert.equal((await expected(call('/cases/' + firstSave.id, { method: 'PATCH', token, data: { revision: 1,
  title: 'Updated follow-up', documentIds: [] } }), 200, 'change case evidence')).title, 'Updated follow-up');

if (process.argv.includes('--check-outage')) {
  const compose = (...args) => execFileSync('docker', ['compose', ...args], { stdio: 'inherit' });
  compose('stop', 'scamshield');
  try {
    const partial = await run(offerInput, randomUUID(), 'partial');
    assert.ok(partial.steps.some(step => step.service === 'scamshield' && step.status === 'failed' && step.attempts === 2));
    assert.ok(partial.result.documents.length && partial.result.resolution.sources.length);
  } finally {
    compose('up', '--no-build', '--wait', '--wait-timeout', '120', 'scamshield');
  }
  assert.equal((await run(offerInput)).result.fraud.risk, 'high');
  console.log('ScamShield outage preserved evidence and guidance, and a new request recovered after restart.');
}
console.log('Set 2 API passed for all three flagship workflows, localization, sourced guidance, cases, and ownership boundaries.');
