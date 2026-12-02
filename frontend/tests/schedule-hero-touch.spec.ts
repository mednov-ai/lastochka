import { devices, expect, test } from '@playwright/test';

test.use({ ...devices['Moto G4'], viewport: { width: 360, height: 640 } });

test('касание ссылки первого экрана показывает расписание и при повторном переходе', async ({
  page,
  context,
  browserName,
}) => {
  test.skip(browserName !== 'chromium', 'Жест Android проверяется через Chromium DevTools.');
  const cdp = await context.newCDPSession(page);
  await cdp.send('Emulation.setCPUThrottlingRate', { rate: 6 });
  await page.goto('./');
  await expect(page.locator('main')).toHaveAttribute('data-enhanced', /true|false/);

  const link = page.getByRole('link', { name: 'Посмотреть расписание', exact: true });
  for (let attempt = 0; attempt < 2; attempt++) {
    await page.evaluate(() => scrollTo({ top: 0, behavior: 'instant' }));
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchStart',
      touchPoints: [{ x: 160, y: 530 }],
    });
    for (let y = 510; y >= 110; y -= 20) {
      await cdp.send('Input.dispatchTouchEvent', {
        type: 'touchMove',
        touchPoints: [{ x: 160, y }],
      });
      await page.evaluate(() => new Promise(requestAnimationFrame));
    }
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
    await link.tap();
    await expect(page).toHaveURL(/#schedule$/);
    await expect
      .poll(() =>
        page.locator('#schedule-heading').evaluate((heading) => {
          const rect = heading.getBoundingClientRect();
          return (
            rect.top >= document.querySelector('header')!.getBoundingClientRect().bottom &&
            rect.bottom <= innerHeight
          );
        }),
      )
      .toBe(true);
    await expect(link).not.toBeInViewport();
  }
});
