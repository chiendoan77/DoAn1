import { defineConfig, devices } from '@playwright/test'

export default defineConfig({
  testDir: '.',
  testMatch: ['e2e/**/*.spec.ts'],
  fullyParallel: true,
  reporter: 'list',
  use: { baseURL: 'http://localhost:3000', trace: 'retain-on-failure' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: [
    {
      command: 'node ./e2e/mock-gateway.mjs',
      url: 'http://127.0.0.1:18080/health',
      reuseExistingServer: !process.env.CI,
      timeout: 10_000,
    },
    {
      command: 'node ./node_modules/next/dist/bin/next dev --hostname 127.0.0.1',
      url: 'http://127.0.0.1:3000',
      reuseExistingServer: !process.env.CI,
      timeout: 120_000,
      env: { API_GATEWAY_URL: 'http://127.0.0.1:18080' },
    },
  ],
})
