import { defineConfig, devices } from '@playwright/test'
import { Module } from 'node:module'
import path from 'node:path'

process.env.NODE_PATH = [process.env.NODE_PATH, path.resolve(__dirname, 'node_modules')]
  .filter(Boolean)
  .join(path.delimiter)
Module._initPaths()

export default defineConfig({
  testDir: '../tools/screenshots',
  testMatch: 'capture.spec.ts',
  reporter: 'list',
  use: { ...devices['Desktop Chrome'], baseURL: 'http://localhost:3000', viewport: { width: 1600, height: 1300 } },
  webServer: { command: 'node ./node_modules/next/dist/bin/next dev', url: 'http://localhost:3000', reuseExistingServer: !process.env.CI, timeout: 120_000 },
})
