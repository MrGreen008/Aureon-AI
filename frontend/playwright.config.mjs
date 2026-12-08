import { defineConfig } from '@playwright/test';

const recordDemo = process.env.AUREON_RECORD_DEMO === '1';

export default defineConfig({
  testDir: './e2e',
  workers: 1,
  timeout: 100_000,
  use: {
    baseURL: 'http://127.0.0.1:3000',
    channel: process.env.AUREON_BROWSER_CHANNEL,
    ...(recordDemo ? { video: 'on', launchOptions: { slowMo: 400 } } : {}),
  },
});
