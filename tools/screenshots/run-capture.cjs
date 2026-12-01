const { spawnSync } = require('node:child_process')
const { generateKeyPairSync } = require('node:crypto')
const path = require('node:path')

const keys = generateKeyPairSync('rsa', {
  modulusLength: 2048,
  publicKeyEncoding: { type: 'spki', format: 'der' },
  privateKeyEncoding: { type: 'pkcs8', format: 'der' },
})
const frontendPath = path.resolve(__dirname, '..', '..', 'front-end')
const result = spawnSync(process.execPath, [
  './node_modules/@playwright/test/cli.js',
  'test',
  '--config=playwright.screenshots.config.ts',
], {
  cwd: frontendPath,
  env: {
    ...process.env,
    JWT_PUBLIC_KEY_BASE64: keys.publicKey.toString('base64'),
    SCREENSHOT_JWT_PRIVATE_KEY_BASE64: keys.privateKey.toString('base64'),
  },
  stdio: 'inherit',
})

if (result.error) throw result.error
process.exit(result.status ?? 1)
