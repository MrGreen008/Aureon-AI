import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { performance } from 'node:perf_hooks';
import { setTimeout as wait } from 'node:timers/promises';
import { textPdf } from './document-fixtures.mjs';
import * as regression from './release-intents.mjs';
import * as holdout from './release-holdout.mjs';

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
const holdoutRun = process.argv.includes('--holdout');
const { intents, warningSigns } = holdoutRun ? holdout : regression;
const samples = Object.entries(intents).flatMap(([intent, prompts]) => prompts.map((text, index) => ({
  id: `${intent}-${index + 1}`, intent, text, warning: warningSigns.includes(text),
})));
assert.equal(samples.length, 50);
assert.equal(new Set(samples.map(sample => sample.text)).size, samples.length);
if (holdoutRun) {
  const training = new Set(Object.values(regression.intents).flat());
  assert.ok(samples.every(sample => !training.has(sample.text)), 'Holdout prompts must differ from the original prompts.');
}
const mismatches = [];
const warningMismatches = [];
const timing = [];
const fraud = { truePositive: 0, trueNegative: 0, falsePositive: 0, falseNegative: 0 };

async function workflow(input, seconds = 30) {
  const job = await request('/requests', { token, method: 'POST', body: input, key: randomUUID(), status: 202 });
  const deadline = performance.now() + seconds * 1000;
  while (performance.now() < deadline) {
    const report = await request('/requests/' + job.id, { token });
    if (!['running', 'queued'].includes(report.status)) return report;
    await wait(250);
  }
  throw new Error('A workflow did not reach a terminal status before its deadline.');
}

if (process.argv.includes('--live-model')) {
  const body = new FormData();
  body.set('file', new Blob([textPdf(['Employer: Example Works', 'Salary: INR 45000', 'Upfront processing fee: INR 2000'])],
    { type: 'application/pdf' }), 'offer.pdf');
  const document = await request('/documents', { token, body, method: 'POST', status: 201 });
  const cases = [
    ['en', 'Please check this job offer before I pay the processing fee.'],
    ['hi', 'इस नौकरी के प्रस्ताव में पहले भुगतान माँगा गया है।'],
    ['mr', 'मला नोकरीच्या ऑफरसाठी आगाऊ पैसे मागितले. हे योग्य आहे का?'],
  ];
  const results = [];
  try {
    for (const [language, text] of cases) {
      const { status, result } = await workflow({ text, documentIds: [document.id] });
      assert.equal(status, 'succeeded');
      assert.equal(result?.language, language);
      assert.equal(result?.intent, 'offer');
      assert.equal(result?.fraud?.risk, 'high');
      assert.ok(result.fraud.indicators.some(item => item.reference?.documentId === document.id && item.reference.page === 1));
      assert.ok(result.resolution.sources.some(source => source.url === 'https://cybercrime.gov.in/'));
      for (const [kind, amount] of [['salary', '45000'], ['payment_clause', '2000']]) {
        assert.ok(result.documents[0].findings.some(item => item.kind === kind && item.value.includes(amount) && item.evidence.page === 1));
      }
      results.push({ language, summaryMode: result.summaryMode, summary: result.summary });
    }
  } finally {
    const response = await fetch(base + '/documents/' + document.id, { method: 'DELETE',
      headers: { Authorization: 'Bearer ' + token }, signal: AbortSignal.timeout(30_000) });
    assert.equal(response.status, 202);
  }
  console.log(JSON.stringify({ results, factsAndCitationsPreserved: true }, null, 2));
  assert.ok(results.every(result => result.summaryMode === 'model'), 'At least one language used reviewed fallback. Check the running provider configuration.');
  process.exit(0);
}

for (const sample of samples) {
  const start = performance.now();
  const report = await workflow({ text: sample.text });
  timing.push(performance.now() - start);
  const actual = report.result?.intent || report.status;
  if (actual !== sample.intent) mismatches.push({ id: sample.id, expected: sample.intent, actual });
  if (['fraud', 'offer'].includes(sample.intent)) {
    const flagged = ['elevated', 'high'].includes(report.result?.fraud?.risk);
    const outcome = sample.warning ? (flagged ? 'truePositive' : 'falseNegative') : (flagged ? 'falsePositive' : 'trueNegative');
    fraud[outcome]++;
    if (flagged !== sample.warning) warningMismatches.push({ id: sample.id, outcome });
  }
}

const documents = [
  { lines: ['Employer: Example Works. Salary: INR 45000', 'Upfront processing fee: INR 2000'],
    expected: { employer: 'Example Works', salary: '45000', payment_clause: '2000' } },
  { lines: ['Invoice date: 12/01/2026', 'Total: INR 899', 'Refund rejected: return window expired'],
    expected: { transaction_date: '12/01/2026', transaction_amount: '899', refund_reason: 'return window expired' } },
  { lines: ['Monthly rent: INR 15000', 'Deposit: INR 25000', 'Notice period: 30 days', 'Termination requires written notice.'],
    expected: { rent: '15000', deposit: '25000', notice_period: '30 days', termination_clause: 'written notice' } },
];
let fields = 0;
let extracted = 0;
const documentTimings = [];
for (const sample of documents) {
  const input = new FormData();
  input.set('file', new Blob([textPdf(sample.lines)], { type: 'application/pdf' }), 'synthetic.pdf');
  const start = performance.now();
  const report = await request('/document-previews', { token, method: 'POST', body: input });
  documentTimings.push(Math.round(performance.now() - start));
  for (const [kind, value] of Object.entries(sample.expected)) {
    fields++;
    if (report.findings.some(finding => finding.kind === kind && finding.value.includes(value) && finding.evidence.page === 1)) extracted++;
  }
}

const fraction = (n, d) => d ? Number((n / d).toFixed(3)) : null;
timing.sort((a, b) => a - b);
console.log(JSON.stringify({
  sample: holdoutRun ? 'holdout' : 'regression',
  routing: { matched: samples.length - mismatches.length, total: samples.length,
    accuracy: fraction(samples.length - mismatches.length, samples.length), mismatches },
  warnings: { ...fraud, precision: fraction(fraud.truePositive, fraud.truePositive + fraud.falsePositive),
    recall: fraction(fraud.truePositive, fraud.truePositive + fraud.falseNegative), mismatches: warningMismatches },
  nativePdfFields: { extracted, total: fields },
  nativePdfPreviewLatencyMs: { samples: documentTimings, max: Math.max(...documentTimings) },
  textWorkflowLatencyMs: { median: Math.round(timing[Math.ceil(timing.length * .5) - 1]), p95: Math.round(timing[Math.ceil(timing.length * .95) - 1]), max: Math.round(timing.at(-1)) },
}, null, 2));
assert.ok((samples.length - mismatches.length) / samples.length >= .9, 'Routing accuracy fell below the 90% release target.');
assert.equal(extracted, fields, 'A native PDF field or its page reference was lost.');
if (!holdoutRun) assert.equal(warningMismatches.length, 0, 'An established warning indicator changed.');
assert.ok(timing.at(-1) < 10_000, 'A simple request took ten seconds or longer.');
assert.ok(Math.max(...documentTimings) < 60_000, 'A native PDF preview took sixty seconds or longer.');
