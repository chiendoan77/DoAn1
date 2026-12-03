import { expect, test } from '@playwright/test'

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

  await page.goto('/services/cleaning')
  await page.getByRole('button', { name: 'Chọn nhà cung cấp' }).click()
  await page.getByRole('button', { name: 'Chọn gói này' }).click()
  const date = new Date(Date.now() + 2 * 60 * 60 * 1000)
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset())
  await page.getByLabel('Thời gian hẹn').fill(date.toISOString().slice(0, 16))
  await page.getByLabel('Địa chỉ thực hiện').fill('12 Lê Lợi, Hà Nội')
  await page.getByLabel('Mô tả công việc').fill('Dọn dẹp căn hộ hai phòng ngủ')
  await page.getByRole('button', { name: 'Tiếp tục' }).click()
  await page.getByRole('button', { name: 'Gửi yêu cầu' }).click()
  await expect(page.getByRole('dialog', { name: /Đặt lịch dịch vụ/ })).toHaveCount(0)
  expect(bookingBody).toMatchObject({ packageId: 'package-1', address: '12 Lê Lợi, Hà Nội' })
})
