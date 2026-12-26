import { expect, test } from '@playwright/test'

test('Admin header keeps booking management separate from personal links', async ({ page }) => {
  await page.route('**/api/session', route => route.fulfill({ json: { hasSession: true } }))
  await page.route('**/api/backend/me', route => route.fulfill({
    json: { id: 'admin-1', role: 'ADMIN', fullName: 'Admin', email: 'admin@example.com' },
  }))
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto('/')
  const header = page.locator('header.site-header')
  const avatar = header.getByRole('button', { name: 'Tài khoản: Admin' })
  await avatar.click()
  await expect(header.getByRole('button', { name: 'Đăng xuất' })).toBeVisible()
  await expect(header.locator('a[href="/history"]')).toHaveCount(0)
  await expect(header.getByRole('link', { name: 'Hỗ trợ' })).toHaveCount(0)
  await avatar.click()
  await page.setViewportSize({ width: 390, height: 844 })
  await header.getByRole('button', { name: 'Mở menu' }).click()
  await expect(header.getByRole('link', { name: 'Lịch hẹn' })).toHaveAttribute('href', '/admin/bookings')
})
