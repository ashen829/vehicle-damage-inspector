import { defineConfig, devices } from '@playwright/test';

const serve = (app: string, port: number) => ({
  command: `node e2e/serve.mjs ${app} ${String(port)}`,
  url: `http://127.0.0.1:${String(port)}`,
});

// Uses the installed Chrome, which GitHub's runners also have.
export default defineConfig({
  testDir: 'e2e',
  outputDir: 'dist/e2e-results',
  forbidOnly: true,
  fullyParallel: true,
  reporter: 'list',
  use: { channel: 'chrome' },
  projects: [
    { name: 'desktop', use: { viewport: { width: 1280, height: 800 } } },
    { name: 'phone', use: { ...devices['Pixel 7'], channel: 'chrome' } },
  ],
  webServer: process.env['CAPTURE_URL'] ? [] : [serve('capture', 4311), serve('console', 4321)],
});
