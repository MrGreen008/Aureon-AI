import { mkdir, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { chromium } from '@playwright/test';
import { textPdf } from '../tests/document-fixtures.mjs';

const output = process.argv[2] || 'target/demo-fixtures';
await mkdir(output, { recursive: true });

const documents = {
  'job-offer.pdf': ['Employer: Example Works', 'Salary: INR 45000 per month', 'Upfront processing fee: INR 2000'],
  'invoice.pdf': ['Invoice date: 12/01/2026', 'Total: INR 899', 'Order reference: EXAMPLE-045'],
  'rental-agreement.pdf': ['Monthly rent: INR 15000', 'Deposit: INR 25000', 'Notice period: 30 days',
    'Lock-in: 6 months', 'Termination requires written notice.', 'Tenant must pay the electricity bill.'],
};
await Promise.all(Object.entries(documents).map(([name, lines]) => writeFile(join(output, name), textPdf(lines))));

const browser = await chromium.launch({ channel: process.env.AUREON_BROWSER_CHANNEL });
try {
  const page = await browser.newPage({ viewport: { width: 1200, height: 300 } });
  await page.setContent(`<main style="padding: 36px; font: 44px Arial, sans-serif">
    <p>Example seller support</p><p>Refund rejected: return window expired</p></main>`);
  await page.screenshot({ path: join(output, 'refund-rejection.png') });
} finally {
  await browser.close();
}
console.log(`Wrote synthetic demo materials to ${output}`);
