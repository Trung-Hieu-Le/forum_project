import { test, expect } from '@playwright/test'
import { createThread, login, logout, users } from './helpers.js'

test('create a thread, comment on it, and the author is notified live', async ({ browser }) => {
  const title = `E2E thread ${Date.now()}`

  const aliceCtx = await browser.newContext()
  const alice = await aliceCtx.newPage()
  await login(alice, users.alice)
  await createThread(alice, { title, body: 'Hello from the end-to-end test' })

  // Bob opens alice's thread and comments.
  const bobCtx = await browser.newContext()
  const bob = await bobCtx.newPage()
  await login(bob, users.bob)
  await bob.getByText(title).first().click()
  await expect(bob.getByRole('heading', { name: title })).toBeVisible()
  await bob.getByRole('button', { name: 'Add Comment' }).click()
  await bob.locator('.tiptap-editor').last().click()
  await bob.keyboard.type('Nice thread, from bob')
  await bob.getByRole('button', { name: 'Post Comment' }).click()
  await expect(bob.getByText('Nice thread, from bob')).toBeVisible()

  // Alice never reloads: the notification must arrive through the WebSocket.
  await expect(alice.locator('button[aria-label="Notifications"] .badge')).toHaveText('1', {
    timeout: 20_000,
  })

  await logout(bob)
  await logout(alice)
  await aliceCtx.close()
  await bobCtx.close()
})

test('logging out wipes the previous user’s data for the next user', async ({ page }) => {
  await login(page, users.alice)
  await expect(page.locator('button[aria-label="Notifications"] .badge')).toBeVisible()
  await logout(page)
  await login(page, users.bob)
  // Bob has no notifications of his own: nothing of alice's may leak across the sign-out.
  await expect(page.locator('button[aria-label="Notifications"] .badge')).toHaveCount(0)
})
