import { defineConfig, devices } from '@playwright/test'
import { Module } from 'node:module'
import path from 'node:path'

process.env.NODE_PATH = [process.env.NODE_PATH, path.resolve(__dirname, 'node_modules')]
  .filter(Boolean)
  .join(path.delimiter)
Module._initPaths()

const webServerEnv: Record<string, string> = {}
for (const [key, value] of Object.entries(process.env)) {
  if (value !== undefined && key !== 'SCREENSHOT_JWT_PRIVATE_KEY_BASE64') webServerEnv[key] = value
}

export default defineConfig({
  testDir: '../tools/screenshots',
  testMatch: 'capture.spec.ts',
  reporter: 'list',
  use: { ...devices['Desktop Chrome'], baseURL: 'http://localhost:3000', viewport: { width: 1600, height: 1300 } },
  webServer: [
    {
      command: 'node ./e2e/mock-gateway.mjs',
      url: 'http://127.0.0.1:18080/health',
      reuseExistingServer: false,
      timeout: 10_000,
    },
    {
      command: 'node ./node_modules/next/dist/bin/next dev --hostname 127.0.0.1',
      url: 'http://127.0.0.1:3000',
      reuseExistingServer: false,
      timeout: 120_000,
      env: { ...webServerEnv, API_GATEWAY_URL: 'http://127.0.0.1:18080' },
    },
  ],
})
