import { expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import { scannedPdf } from '../../tests/document-fixtures.mjs';

async function createAccount(page: Page) {
  await page.goto('/');
  await page.getByRole('button', { name: 'New to AUREON? Create an account' }).click();
  await page.getByLabel('Email').fill('browser-' + randomUUID() + '@example.test');
  await page.getByLabel('Password', { exact: true }).fill('Local browser test ' + randomUUID());
  await page.getByRole('button', { name: 'Create account', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Document desk' })).toBeVisible();
}

test('mobile account flow, document validation, and signout', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await createAccount(page);
  const largerText = page.getByRole('button', { name: 'Larger text' });
  await largerText.focus();
  await page.keyboard.press('Space');
  await expect(largerText).toHaveAttribute('aria-pressed', 'true');
  expect(await page.evaluate(() => getComputedStyle(document.documentElement).fontSize)).toBe('20px');
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  await page.getByRole('button', { name: 'Paste text' }).click();
  await page.getByLabel('Document text').fill('   ');
  await page.getByRole('button', { name: 'Analyze document' }).click();
  await expect(page.getByRole('alert')).toHaveText('Paste some text to analyze.');
  await page.getByLabel('Document text').fill('Deposit: INR 25000\nMonthly rent: INR 15000');
  await page.getByRole('button', { name: 'Analyze document' }).click();
  await expect(page.getByRole('heading', { name: 'Preview ready' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'What to verify' })).toBeVisible();
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();
  await expect(largerText).toHaveAttribute('aria-pressed', 'true');
  expect(await page.evaluate(() => localStorage.length + sessionStorage.length)).toBe(0);
});

test('uses real OCR for a PNG, JPEG, and image-only PDF', async ({ page }, info) => {
  await createAccount(page);
  const fixture = await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 1000;
    canvas.height = 400;
    const context = canvas.getContext('2d')!;
    context.fillStyle = 'white';
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.fillStyle = 'black';
    context.font = '52px Arial, sans-serif';
    context.fillText('Monthly rent: INR 15000', 65, 125);
    context.fillText('Deposit: INR 25000', 65, 245);
    return { png: canvas.toDataURL('image/png').split(',')[1], jpeg: canvas.toDataURL('image/jpeg', .95).split(',')[1] };
  });
  const jpeg = Buffer.from(fixture.jpeg, 'base64');
  const results = [];
  for (const file of [
    { name: 'rent.png', mimeType: 'image/png', buffer: Buffer.from(fixture.png, 'base64') },
    { name: 'rent.jpg', mimeType: 'image/jpeg', buffer: jpeg },
    { name: 'rent.pdf', mimeType: 'application/pdf', buffer: scannedPdf(jpeg, 1000, 400) },
  ]) {
    await page.getByLabel('Document', { exact: true }).setInputFiles(file);
    const start = performance.now();
    await page.getByRole('button', { name: 'Analyze document' }).click();
    await expect(page.getByRole('heading', { name: 'Preview ready' })).toBeVisible({ timeout: 60_000 });
    const findings = page.getByRole('listitem').filter({ hasText: 'medium confidence' });
    await expect(findings.filter({ hasText: /rent\s*Page 1.*15000/is })).toBeVisible();
    await expect(findings.filter({ hasText: /deposit\s*Page 1.*25000/is })).toBeVisible();
    const milliseconds = Math.round(performance.now() - start);
    expect(milliseconds).toBeLessThan(60_000);
    results.push({ file: file.name, fieldsMatched: 2, expectedFields: 2, milliseconds });
  }
  await info.attach('scanned-ocr-results', { body: JSON.stringify(results, null, 2), contentType: 'application/json' });
  console.log('Scanned OCR results', JSON.stringify(results));
});
