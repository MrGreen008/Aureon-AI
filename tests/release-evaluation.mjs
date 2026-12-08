import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { performance } from 'node:perf_hooks';
import { setTimeout as wait } from 'node:timers/promises';
import { textPdf } from './document-fixtures.mjs';
import { intents, warningSigns } from './release-intents.mjs';

const base = 'http://127.0.0.1:3000/api/v1';
const account = { email: 'release-' + randomUUID() + '@example.test', password: 'Synthetic release ' + randomUUID() };

async function request(path, { token, body, method = 'GET', key, status = 200 } = {}) {
  const headers = {};
  if (token) headers.Authorization = 'Bearer ' + token;
  if (key) headers['Idempotency-Key'] = key;
  if (body !== undefined && !(body instanceof FormData)) headers['Content-Type'] = 'application/json';
  const response = await fetch(base + path, { method, headers, signal: AbortSignal.timeout(30_000),
    body: body === undefined || body instanceof FormData ? body : JSON.stringify(body) });
  assert.equal(response.status, status, `${method} ${path}`);
  return response.json();
}

await request('/auth/signup', { body: account, method: 'POST', status: 201 });
const { accessToken: token } = await request('/auth/login', { body: account, method: 'POST' });
const samples = Object.entries(intents).flatMap(([intent, prompts]) => prompts.map((text, index) => ({
  id: `${intent}-${index + 1}`, intent, text, warning: warningSigns.includes(text),
})));
assert.equal(samples.length, 50);
assert.equal(new Set(samples.map(sample => sample.text)).size, samples.length);
const mismatches = [];
const timing = [];
const fraud = { truePositive: 0, trueNegative: 0, falsePositive: 0, falseNegative: 0 };

for (const sample of samples) {
  const start = performance.now();
  const job = await request('/requests', { token, method: 'POST', body: { text: sample.text }, key: randomUUID(), status: 202 });
  let report;
  for (let attempt = 0; attempt < 100; attempt++) {
    report = await request('/requests/' + job.id, { token });
    if (!['running', 'queued'].includes(report.status)) break;
    await wait(250);
  }
  assert.ok(report && !['queued', 'running'].includes(report.status), sample.id + ' did not finish');
  timing.push(performance.now() - start);
  const actual = report.result?.intent || report.status;
  if (actual !== sample.intent) mismatches.push({ id: sample.id, expected: sample.intent, actual });
  if (['fraud', 'offer'].includes(sample.intent)) {
    const flagged = ['elevated', 'high'].includes(report.result?.fraud?.risk);
    const outcome = sample.warning ? (flagged ? 'truePositive' : 'falseNegative') : (flagged ? 'falsePositive' : 'trueNegative');
    fraud[outcome]++;
  }
}

const documents = [
  { lines: ['Employer: Example Works', 'Salary: INR 45000', 'Upfront processing fee: INR 2000'],
    expected: { employer: 'Example Works', salary: '45000', payment_clause: '2000' } },
  { lines: ['Invoice date: 12/01/2026', 'Total: INR 899', 'Refund rejected: return window expired'],
    expected: { transaction_date: '12/01/2026', transaction_amount: '899', refund_reason: 'return window expired' } },
  { lines: ['Monthly rent: INR 15000', 'Deposit: INR 25000', 'Notice period: 30 days', 'Termination requires written notice.'],
    expected: { rent: '15000', deposit: '25000', notice_period: '30 days', termination_clause: 'written notice' } },
];
let fields = 0;
let extracted = 0;
for (const sample of documents) {
  const input = new FormData();
  input.set('file', new Blob([textPdf(sample.lines)], { type: 'application/pdf' }), 'synthetic.pdf');
  const report = await request('/document-previews', { token, method: 'POST', body: input });
  for (const [kind, value] of Object.entries(sample.expected)) {
    fields++;
    if (report.findings.some(finding => finding.kind === kind && finding.value.includes(value) && finding.evidence.page === 1)) extracted++;
  }
}

const fraction = (n, d) => d ? Number((n / d).toFixed(3)) : null;
timing.sort((a, b) => a - b);
console.log(JSON.stringify({
  routing: { matched: samples.length - mismatches.length, total: samples.length,
    accuracy: fraction(samples.length - mismatches.length, samples.length), mismatches },
  warnings: { ...fraud, precision: fraction(fraud.truePositive, fraud.truePositive + fraud.falsePositive),
    recall: fraction(fraud.truePositive, fraud.truePositive + fraud.falseNegative) },
  nativePdfFields: { extracted, total: fields },
  textWorkflowLatencyMs: { median: Math.round(timing[Math.ceil(timing.length * .5) - 1]), p95: Math.round(timing[Math.ceil(timing.length * .95) - 1]) },
}, null, 2));
assert.ok((samples.length - mismatches.length) / samples.length >= .9, 'Routing accuracy fell below the 90% release target.');
