import { expect, test } from '@playwright/test'

test('customer selects a provider package and submits a booking', async ({ page }) => {
  let bookingBody: Record<string, unknown> | undefined
  await page.route('**/api/**', async (route) => {
    const url = new URL(route.request().url())
    if (url.pathname.includes('/providers/page')) return route.fulfill({ json: { content: [{ id: 'provider-1', fullName: 'Minh Nguyễn', categoryIds: ['cleaning'], rating: 4.8, reviewCount: 10, address: 'Hà Nội', imageUrl: 'https://example.com/provider.jpg', description: 'Dọn nhà chuyên nghiệp' }], totalPages: 1 } })
    if (url.pathname.includes('/catalog/packages')) return route.fulfill({ json: { content: [{ id: 'package-1', providerId: 'provider-1', providerPhone: '0900000000', name: 'Dọn nhà tiêu chuẩn', description: 'Gói dọn dẹp nhà', price: 250000, durationMinutes: 120, categoryId: 'cleaning', status: 'APPROVED' }] } })
    if (url.pathname.endsWith('/me')) return route.fulfill({ json: { id: 'customer-1', role: 'CUSTOMER', fullName: 'Lan', phoneNumber: '0900000000' } })
    if (url.pathname.includes('/customer/profile')) return route.fulfill({ json: { displayName: 'Lan', phoneNumber: '0900000000', defaultAddress: '12 Lê Lợi, Hà Nội' } })
    if (url.pathname.endsWith('/bookings')) {
      bookingBody = route.request().postDataJSON()
      return route.fulfill({ status: 201, json: { id: 'booking-1', ...bookingBody } })
    }
    return route.fulfill({ json: [] })
  })

  await page.goto('/services/cleaning')
  await page.getByRole('button', { name: 'Chọn nhà cung cấp' }).click()
  await page.getByLabel('Gói dịch vụ').selectOption('package-1')
  const date = new Date(Date.now() + 2 * 60 * 60 * 1000)
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset())
  await page.getByLabel('Thời gian hẹn').fill(date.toISOString().slice(0, 16))
  await page.getByLabel('Địa chỉ thực hiện').fill('12 Lê Lợi, Hà Nội')
  await page.getByLabel('Mô tả công việc').fill('Dọn dẹp căn hộ hai phòng ngủ')
  await page.getByRole('button', { name: 'Tiếp tục' }).click()
  await page.getByRole('button', { name: 'Gửi yêu cầu' }).click()
  await expect(page.getByRole('status')).toContainText(/Đã gửi yêu cầu/)
  expect(bookingBody).toMatchObject({ packageId: 'package-1', address: '12 Lê Lợi, Hà Nội' })
})
