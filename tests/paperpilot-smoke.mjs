import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { textPdf } from './document-fixtures.mjs';

const gateway = 'http://127.0.0.1:8080';
const frontend = 'http://127.0.0.1:3000';
const route = '/api/v1/document-previews';
const credentials = JSON.stringify({ email: 'document-' + randomUUID() + '@example.test', password: 'Local paper smoke ' + randomUUID() });

async function auth(path) {
  return fetch(gateway + '/api/v1/auth/' + path, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: credentials, signal: AbortSignal.timeout(15_000),
  });
}

assert.equal((await auth('signup')).status, 201);
const login = await auth('login');
assert.equal(login.status, 200);
const { accessToken } = await login.json();

function preview(body, { authorized = true, origin = frontend } = {}) {
  return fetch(origin + route, {
    method: 'POST', body, headers: authorized ? { Authorization: 'Bearer ' + accessToken } : {}, signal: AbortSignal.timeout(70_000),
  });
}

function textForm(text) {
  const body = new FormData();
  body.set('text', text);
  return body;
}

function fileForm(bytes, type, name = 'synthetic.pdf') {
  const body = new FormData();
  body.set('file', new Blob([bytes], { type }), name);
  return body;
}

assert.equal((await preview(textForm('Rent: 15000'), { authorized: false })).status, 401);
const contractPdf = textPdf(['Monthly rent: INR 15000', 'Deposit: INR 25000', 'Notice period: 30 days', 'Tenant must maintain the fixtures.']);
const pdf = await preview(fileForm(contractPdf, 'application/pdf'));
assert.equal(pdf.status, 200);
assert.ok(pdf.headers.get('cache-control')?.includes('no-store'));
const rental = await pdf.json();
assert.equal(rental.status, 'complete');
assert.deepEqual(rental.findings.map(finding => finding.kind), ['rent', 'deposit', 'notice_period', 'obligation']);
assert.ok(rental.findings.every(finding => finding.evidence.page === 1 && finding.evidence.documentId === rental.documentId));

const result = await preview(textForm('Employer: reader@example.test\nSalary: INR 45000\nUpfront processing fee: INR 2000'));
assert.equal(result.status, 200);
const offer = await result.json();
assert.deepEqual(offer.findings.map(finding => finding.kind), ['employer', 'salary', 'payment_clause']);
assert.ok(!JSON.stringify(offer).includes('reader@example.test'));
assert.ok(offer.summary.includes('[redacted]'));

const receipt = await preview(textForm('Transaction date: 12/01/2026\nTotal: INR 899\nRefund rejected: return window expired'));
assert.equal(receipt.status, 200);
assert.deepEqual((await receipt.json()).findings.map(finding => finding.kind), ['transaction_date', 'transaction_amount', 'refund_reason']);

const marathi = await preview(textForm('भाडे: ₹ १५०००\nअनामत: ₹ २५०००'));
assert.equal(marathi.status, 200);
assert.ok((await marathi.json()).findings[0].value.includes('१५०००'));

const sparse = await preview(textForm('---'));
assert.equal(sparse.status, 200);
assert.equal((await sparse.json()).status, 'insufficient_text');

const both = fileForm(contractPdf, 'application/pdf');
both.set('text', 'Rent: 15000');
for (const [form, status] of [
  [both, 400],
  [textForm('   '), 400],
  [textForm('x'.repeat(20_001)), 400],
  [fileForm(Buffer.alloc(0), 'application/pdf'), 400],
  [fileForm(Buffer.from('not a document'), 'application/pdf'), 415],
  [fileForm(contractPdf, 'image/jpeg'), 415],
  [fileForm(Buffer.from('%PDF-broken'), 'application/pdf'), 422],
  [fileForm(Buffer.alloc(10 * 1024 * 1024 + 1), 'application/pdf'), 413],
]) {
  const response = await preview(form, { origin: gateway });
  assert.equal(response.status, status, 'Preview must reject invalid input at the expected boundary');
}

const internal = await fetch(gateway + '/internal/v1/documents/analyze', {
  method: 'POST', body: textForm('test'), signal: AbortSignal.timeout(5_000),
});
assert.equal(internal.status, 404);
console.log('PaperPilot previews passed for the three document scenarios, Marathi text, redaction, authorization, and invalid inputs.');
