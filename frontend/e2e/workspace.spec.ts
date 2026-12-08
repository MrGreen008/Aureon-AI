import { expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import { textPdf } from '../../tests/document-fixtures.mjs';

async function openWorkspace(page: Page, width: number) {
  await page.setViewportSize({ width, height: 860 });
  await page.goto('/');
  await page.getByRole('button', { name: 'New to AUREON? Create an account' }).click();
  await page.getByLabel('Email').fill('workspace-browser-' + randomUUID() + '@example.test');
  await page.getByLabel('Password', { exact: true }).fill('Workspace browser ' + randomUUID());
  await page.getByRole('button', { name: 'Create account', exact: true }).click();
  await page.getByRole('button', { name: 'Guided analysis' }).click();
}

function pdf(name: string, lines: string[]) {
  return { name, mimeType: 'application/pdf', buffer: textPdf(lines) };
}

test('mobile refund uses evidence, a sourced draft, and saved case actions', async ({ page }) => {
  await openWorkspace(page, 360);
  const image = await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 1200;
    canvas.height = 300;
    const context = canvas.getContext('2d')!;
    context.fillStyle = 'white';
    context.fillRect(0, 0, 1200, 300);
    context.fillStyle = 'black';
    context.font = '44px Arial, sans-serif';
    context.fillText('Refund rejected: return window expired', 55, 145);
    return canvas.toDataURL().split(',')[1];
  });
  await page.getByLabel('Describe what happened').fill('Help me respond to a denied refund.');
  await page.getByLabel('Evidence files').setInputFiles([
    pdf('invoice.pdf', ['Invoice date: 12/01/2026', 'Total: INR 899']),
    { name: 'refund-rejection.png', mimeType: 'image/png', buffer: Buffer.from(image, 'base64') },
  ]);
  await page.getByRole('button', { name: 'Start analysis' }).click();
  await expect(page.getByText('succeeded', { exact: true })).toBeVisible({ timeout: 35_000 });
  await expect(page.getByRole('heading', { name: 'Official guidance' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Document evidence 2' })).toBeVisible();
  await page.getByText('Review complaint draft', { exact: true }).click();
  await expect(page.getByText('Request to review refund decision', { exact: true })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  await page.getByRole('button', { name: 'Save as case' }).click();
  await expect(page.getByText('Saved to your cases.', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Saved cases', exact: true }).click();
  await page.getByRole('button', { name: /Refund dispute/ }).click();
  await page.getByLabel('Case status').selectOption('in_progress');
  await expect(page.getByLabel('Case status')).toHaveValue('in_progress');
  const action = page.getByRole('checkbox', { name: 'Collect your records' });
  const savedAction = page.waitForResponse(response => response.request().method() === 'PATCH' && response.url().includes('/api/v1/cases/'));
  await action.check();
  expect((await savedAction).status()).toBe(200);
  await expect(action).toBeChecked();
  await page.getByRole('button', { name: 'Guided analysis', exact: true }).click();
  await page.getByRole('button', { name: 'Saved cases', exact: true }).click();
  await page.getByRole('button', { name: /Refund dispute/ }).click();
  await expect(page.getByRole('checkbox', { name: 'Collect your records' })).toBeChecked();
  await expect(page.getByRole('heading', { name: 'Saved analyses' })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});

test('desktop reviews a Marathi offer and a rental agreement', async ({ page }) => {
  await openWorkspace(page, 1440);
  await page.getByLabel('Describe what happened').fill('मला नोकरीच्या ऑफरसाठी आगाऊ पैसे मागितले. हे योग्य आहे का?');
  await page.getByLabel('Evidence files').setInputFiles(pdf('offer.pdf', ['Employer: Example Works', 'Salary: INR 45000', 'Upfront fee: INR 2000']));
  await page.getByRole('button', { name: 'Start analysis' }).click();
  await expect(page.getByText('high risk', { exact: true })).toBeVisible({ timeout: 35_000 });
  await expect(page.locator('[lang="mr"]')).toContainText('अधिकृत');
  await expect(page.getByRole('listitem').filter({ hasText: /salary .*Page 1.*45000/s }).first()).toBeVisible();
  await expect(page.getByRole('link', { name: 'National Cyber Crime Reporting Portal' })).toHaveAttribute('href', 'https://cybercrime.gov.in/');
  await page.getByText('Workflow history', { exact: true }).click();
  for (const service of ['AccessAI', 'PaperPilot', 'ScamShield', 'LifeBridge']) {
    await expect(page.getByRole('listitem').filter({ hasText: new RegExp('^' + service + ' ·') }).first()).toBeVisible();
  }
  await page.getByLabel('Describe what happened').fill('Review my rental agreement.');
  await page.getByLabel('Evidence files').setInputFiles(pdf('lease.pdf', ['Monthly rent: INR 15000', 'Deposit: INR 25000',
    'Notice period: 30 days', 'Lock-in: 6 months', 'Termination requires written notice.']));
  await page.getByRole('button', { name: 'Start analysis' }).click();
  await expect(page.getByRole('heading', { name: 'What to verify' })).toBeVisible({ timeout: 35_000 });
  await expect(page.getByRole('listitem').filter({ hasText: /rent .*Page 1.*15000/s }).first()).toBeVisible();
  await expect(page.getByRole('listitem').filter({ hasText: /lock in period .*Page 1.*6 months/s }).first()).toBeVisible();
  await expect(page.getByRole('listitem').filter({ hasText: /termination clause .*Page 1.*written notice/s }).first()).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});
