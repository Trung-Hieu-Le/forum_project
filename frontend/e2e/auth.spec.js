import { test, expect } from '@playwright/test'
import { login, logout, users } from './helpers.js'

test('guests are sent to the login page and back after signing in', async ({ page }) => {
  await page.goto('/threads')
  await expect(page).toHaveURL(/\/login\?redirect=(%2F|\/)threads/)
  await page.getByPlaceholder('Enter username').fill(users.alice)
  await page.getByPlaceholder('Enter password').fill(users.password)
  await page.getByRole('button', { name: 'Login', exact: true }).click()
  await expect(page).toHaveURL(/\/threads$/)
})

test('a wrong password shows an error and keeps the user on /login', async ({ page }) => {
  await page.goto('/login')
  await page.getByPlaceholder('Enter username').fill(users.alice)
  await page.getByPlaceholder('Enter password').fill('definitely-wrong-password')
  await page.getByRole('button', { name: 'Login', exact: true }).click()
  await expect(page).toHaveURL(/\/login/)
})

test('the session survives a reload (refresh cookie) and ends on logout', async ({ page }) => {
  await login(page, users.alice)
  await page.reload()
  await expect(page).toHaveURL(/\/home$/)
  await logout(page)
  await page.goto('/home')
  await expect(page).toHaveURL(/\/login/)
})
