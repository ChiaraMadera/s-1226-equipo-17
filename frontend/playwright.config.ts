import { defineConfig, devices } from '@playwright/test'

// E2E contra el backend real y una base de prueba (ver README.md).
// No se usa `webServer`: el frontend solo no alcanza (hace falta Postgres y el backend),
// así que en local y en CI se levantan los tres a mano y Playwright solo corre los tests.
export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
})
