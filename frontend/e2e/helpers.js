import { expect } from '@playwright/test'

export const users = {
  alice: process.env.E2E_USER_ALICE,
  bob: process.env.E2E_USER_BOB,
  password: process.env.E2E_PASSWORD,
}

export async function login(page, username) {
  await page.goto('/login')
  await page.getByPlaceholder('Enter username').fill(username)
  await page.getByPlaceholder('Enter password').fill(users.password)
  await page.getByRole('button', { name: 'Login', exact: true }).click()
  await expect(page).toHaveURL(/\/home$/)
}

export async function logout(page) {
  await page.getByRole('button', { name: 'Logout' }).click()
  await expect(page).toHaveURL(/\/login/)
}

export async function createThread(page, { title, body }) {
  await page.getByRole('button', { name: 'Create Post' }).first().click()
  await page.getByLabel('Title *').fill(title)
  await page.getByLabel('Topic *').selectOption({ index: 1 })
  await page.locator('.tiptap-editor').first().click()
  await page.keyboard.type(body)
  await page.getByRole('button', { name: 'Create Thread' }).click()
  await expect(page.getByText(title).first()).toBeVisible()
}
