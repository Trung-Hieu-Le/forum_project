import { defineConfig } from '@playwright/test'

// End-to-end tests run against the full docker compose stack (nginx on :8888), not the Vite dev server.
export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL || 'http://localhost:8888',
    locale: 'en-US',
    trace: 'retain-on-failure',
  },
})
