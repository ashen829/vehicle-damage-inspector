import { AxeBuilder } from '@axe-core/playwright';
import { expect, test } from '@playwright/test';

// Set these to test running containers instead of a local build.
const captureUrl = process.env['CAPTURE_URL'] ?? 'http://127.0.0.1:4311/';
const consoleUrl = process.env['CONSOLE_URL'] ?? 'http://127.0.0.1:4321/';

const apps = [
  { url: captureUrl, title: 'Vehicle Inspection' },
  { url: consoleUrl, title: 'Inspection Console' },
];

for (const { url, title } of apps) {
  test(`${title} opens without errors or accessibility problems`, async ({ page }) => {
    const problems: string[] = [];
    page.on('console', (message) => {
      if (['error', 'warning'].includes(message.type())) problems.push(message.text());
    });
    page.on('pageerror', (error) => problems.push(error.message));
    page.on('response', (response) => {
      if (response.status() >= 400) problems.push(`${String(response.status())} ${response.url()}`);
    });

    await page.goto(url);

    await expect(page).toHaveTitle(title);
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible();
    const accessibility = await new AxeBuilder({ page }).analyze();
    expect(accessibility.violations).toEqual([]);
    expect(problems).toEqual([]);
  });
}

test('Vehicle Inspection reloads offline', async ({ page, context }) => {
  await page.goto(captureUrl);
  await page.evaluate(() => navigator.serviceWorker.ready.then(() => undefined));
  await page.reload();
  await expect
    .poll(() => page.evaluate(() => navigator.serviceWorker.controller !== null))
    .toBe(true);

  await context.setOffline(true);
  await page.reload();

  await expect(page.getByRole('heading', { name: 'Vehicle Inspection' })).toBeVisible();
});
