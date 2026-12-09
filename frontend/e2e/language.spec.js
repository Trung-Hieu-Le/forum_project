import { test, expect } from '@playwright/test'
import { login, users } from './helpers.js'

test('the chosen language sticks across reloads and is saved to the account', async ({
  page,
  browser,
}) => {
  await login(page, users.alice)
  await page.getByRole('button', { name: 'Language' }).click()
  await page.getByRole('button', { name: 'Tiếng Việt' }).click()
  await expect(page.locator('html')).toHaveAttribute('lang', 'vi')
  await expect(page.getByRole('button', { name: 'Đăng xuất' })).toBeVisible()

  // Reload: it must NOT snap back to English (the old bug).
  await page.reload()
  await expect(page.locator('html')).toHaveAttribute('lang', 'vi')
  await expect(page.getByRole('button', { name: 'Đăng xuất' })).toBeVisible()

  // A brand-new browser (empty localStorage) gets the language from the account.
  const fresh = await browser.newContext()
  const other = await fresh.newPage()
  await login(other, users.alice)
  await expect(other.locator('html')).toHaveAttribute('lang', 'vi')
  await fresh.close()

  // Put it back so other specs run in English.
  await page.getByRole('button', { name: 'Ngôn ngữ' }).click()
  await page.getByRole('button', { name: 'English' }).click()
  await expect(page.locator('html')).toHaveAttribute('lang', 'en')
})
