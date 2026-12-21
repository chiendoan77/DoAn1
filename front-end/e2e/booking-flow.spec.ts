import { expect, test } from '@playwright/test'
import { vietnamInputValue } from '../src/shared/lib/booking-time'

test('anonymous visitors are redirected from Admin pages to login', async ({ page }) => {
  await page.goto('/admin/accounts')
  await expect(page).toHaveURL(/\/login\?next=%2Fadmin%2Faccounts/)
})

test('customer selects a provider package and submits a booking', async ({ page }) => {
  let bookingBody: Record<string, unknown> | undefined
  await page.route('**/*', async (route) => {
    const url = new URL(route.request().url())
    if (url.pathname === '/api/session') return route.fulfill({ json: { hasSession: true } })
    if (!url.pathname.includes('/api/backend/')) return route.continue()
    if (url.pathname.includes('/providers/page')) return route.fulfill({ json: { content: [{ id: 'provider-1', fullName: 'Minh Nguyễn', categoryIds: ['cleaning'], rating: 4.8, reviewCount: 10, address: 'Hà Nội', imageUrl: 'https://example.com/provider.jpg', description: 'Dọn nhà chuyên nghiệp' }], totalPages: 1, totalElements: 1, size: 12, number: 0 } })
    if (url.pathname.includes('/catalog/packages')) return route.fulfill({ json: { content: [{ id: 'package-1', providerId: 'provider-1', providerPhone: '0900000000', name: 'Dọn nhà tiêu chuẩn', description: 'Gói dọn dẹp nhà', price: 250000, durationMinutes: 120, categoryId: 'cleaning', status: 'APPROVED' }], totalPages: 1, totalElements: 1, size: 8, number: 0 } })
    if (url.pathname.endsWith('/me')) return route.fulfill({ json: { id: 'customer-1', role: 'CUSTOMER', fullName: 'Lan', phoneNumber: '0900000000', email: 'lan@example.com', username: 'lan' } })
    if (url.pathname.includes('/customer/profile')) return route.fulfill({ json: { displayName: 'Lan', phoneNumber: '0900000000', defaultAddress: '12 Lê Lợi, Hà Nội' } })
    if (url.pathname.endsWith('/bookings')) {
      bookingBody = route.request().postDataJSON()
      return route.fulfill({ status: 201, json: { id: 'booking-1', ...bookingBody } })
    }
    return route.fulfill({ json: [] })
  })

  await page.setViewportSize({ width: 1920, height: 1080 })
  await page.goto('/services/cleaning')
  const categoryIntro = page.locator('#content-start')
  await expect(categoryIntro.getByRole('search')).toBeVisible()
  await expect(categoryIntro.getByRole('searchbox', { name: 'Tìm nhà cung cấp' })).toBeVisible()
  await expect(categoryIntro.getByLabel('Đánh giá tối thiểu')).toBeVisible()
  await expect(categoryIntro.getByLabel('Sắp xếp')).toBeVisible()
  const providerCard = page.getByRole('button', { name: /Minh Nguyễn/ })
  await expect(providerCard).toBeVisible()
  await expect.poll(async () => {
    const grid = providerCard.locator('..')
    return grid.evaluate((element) => getComputedStyle(element).gridTemplateColumns.split(' ').length)
  }).toBe(5)
  await providerCard.click()
  await page.setViewportSize({ width: 375, height: 480 })
  const bookingDialog = page.getByRole('dialog', { name: 'Đặt lịch dịch vụ' })
  await expect(bookingDialog).toBeVisible()
  expect(await bookingDialog.evaluate((element) => element.getBoundingClientRect().height)).toBeLessThanOrEqual(464)
  const bookingContent = bookingDialog.locator('div.min-h-0.overflow-y-auto')
  expect(await bookingContent.evaluate((element) => getComputedStyle(element).overflowY)).toBe('auto')
  expect(await bookingContent.evaluate((element) => element.scrollHeight > element.clientHeight)).toBe(true)
  const packageOption = page.getByRole('button', { name: /Dọn nhà tiêu chuẩn/ })
  await packageOption.click()
  await expect(packageOption).toHaveAttribute('aria-pressed', 'true')
  // The booking form reads its time as Vietnam time (see shared/lib/booking-time), not the runner's zone.
  await page.getByLabel('Thời gian hẹn').fill(vietnamInputValue(new Date(Date.now() + 2 * 60 * 60 * 1000)))
  await page.getByLabel('Địa chỉ thực hiện').fill('12 Lê Lợi, Hà Nội')
  await page.getByLabel('Mô tả công việc').fill('Dọn dẹp căn hộ hai phòng ngủ')
  await page.getByRole('button', { name: 'Tiếp tục' }).click()
  await page.getByRole('button', { name: 'Gửi yêu cầu' }).click()
  await expect(page.getByRole('dialog', { name: /Đặt lịch dịch vụ/ })).toHaveCount(0)
  expect(bookingBody).toMatchObject({ packageId: 'package-1', address: '12 Lê Lợi, Hà Nội' })
})
