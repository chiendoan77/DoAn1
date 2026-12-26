import { expect, test } from '@playwright/test'

test('registration preserves shared fields when switching roles', async ({ page }) => {
  await page.route('**/api/session', route => route.fulfill({ json: { hasSession: false } }))
  await page.goto('/register?role=PROVIDER')
  await expect(page.getByRole('button', { name: /Nhà cung cấp/ })).toHaveAttribute('aria-pressed', 'true')
  await expect(page.locator('#providerAddress')).toBeVisible()
  await page.locator('#fullName').fill('Lan Nguyễn')
  await page.getByRole('button', { name: /Khách hàng/ }).click()
  await expect(page.locator('#address')).toBeVisible()
  await expect(page.locator('#providerAddress')).toHaveCount(0)
  await expect(page.locator('#fullName')).toHaveValue('Lan Nguyễn')
  await page.getByRole('button', { name: /Nhà cung cấp/ }).click()
  await expect(page.locator('#description')).toBeVisible()
  await expect(page.locator('#fullName')).toHaveValue('Lan Nguyễn')
})
