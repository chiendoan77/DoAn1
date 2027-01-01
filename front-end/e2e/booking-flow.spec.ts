import { expect, test } from '@playwright/test'
import { vietnamInputValue } from '../src/shared/utils/booking-time'

test('anonymous visitors are redirected from Admin pages to login', async ({ page }) => {
  await page.goto('/admin/accounts')
  await expect(page).toHaveURL(/\/login\?next=%2Fadmin%2Faccounts/)
})

test('guest filters providers on mobile and keeps the service link when signing in', async ({ page }) => {
  const errors: string[] = []
  page.on('pageerror', error => errors.push(error.message))
  await page.setViewportSize({ width: 390, height: 844 })
  await page.route('**/api/session', route => route.fulfill({ json: { hasSession: false } }))
  await page.route('**/api/backend/services/**', route => {
    const query = new URL(route.request().url()).searchParams
    const matched = query.get('q') === 'Hà Nội' && query.get('minRating') === '4.5'
    const content = matched ? [{
      id: 'provider-2', fullName: 'An Trần', categoryIds: ['cleaning'], rating: 4.9,
      reviewCount: 17, address: 'Hà Nội', description: 'Vệ sinh nhà ở', imageUrl: null,
    }] : []
    return route.fulfill({ json: { content, totalPages: 1, totalElements: content.length, size: 12, number: 0 } })
  })

  await page.goto('/')
  await page.getByRole('link', { name: /^Dọn dẹp nhà:/ }).click()
  await page.getByRole('searchbox', { name: 'Tìm nhà cung cấp' }).fill('  Hà Nội  ')
  await page.getByLabel('Đánh giá tối thiểu').click()
  await page.getByRole('dialog').getByRole('button', { name: 'Từ 4,5 sao' }).click()
  await page.getByRole('button', { name: 'Tìm kiếm' }).click()
  await page.getByRole('button', { name: /An Trần/ }).click()
  const prompt = page.getByRole('dialog', { name: 'Đăng nhập để đặt lịch' })
  await prompt.getByRole('link', { name: 'Đăng nhập' }).click()
  await expect(page).toHaveURL(/\/login\?next=%2Fservices%2Fcleaning/)
  await page.getByRole('button', { name: 'Hiện mật khẩu' }).click()
  await expect(page.locator('#password')).toHaveAttribute('type', 'text')
  await page.getByRole('button', { name: 'Ẩn mật khẩu' }).click()
  await expect(page.locator('#password')).toHaveAttribute('type', 'password')
  expect(errors).toEqual([])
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
      const firstAttempt = !bookingBody
      bookingBody = route.request().postDataJSON()
      if (firstAttempt) return route.fulfill({ status: 409, json: { detail: 'Nhà cung cấp đã có lịch hẹn khác trong khung giờ này.' } })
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
  }).toBe(2)
  await providerCard.click()
  await page.setViewportSize({ width: 375, height: 480 })
  const bookingDialog = page.getByRole('dialog', { name: 'Đặt lịch dịch vụ' })
  await expect(bookingDialog).toBeVisible()
  expect(await bookingDialog.evaluate((element) => element.getBoundingClientRect().height)).toBe(480)
  const bookingContent = bookingDialog.locator('div.min-h-0.overflow-y-auto')
  expect(await bookingContent.evaluate((element) => getComputedStyle(element).overflowY)).toBe('auto')
  expect(await bookingContent.evaluate((element) => element.scrollHeight > element.clientHeight)).toBe(true)
  const packageOption = page.getByRole('button', { name: /Dọn nhà tiêu chuẩn/ })
  await packageOption.click()
  await expect(packageOption).toHaveAttribute('aria-pressed', 'true')
  // The booking form reads its time as Vietnam time (see shared/utils/booking-time), not the runner's zone.
  const appointment = page.getByLabel('Thời gian hẹn')
  const value = vietnamInputValue(new Date(Date.now() + 2 * 60 * 60 * 1000))
  await appointment.fill(value)
  await page.getByText('Chỉnh giờ bằng đồng hồ').click()
  await bookingDialog.getByRole('button', { name: 'PM', exact: true }).click()
  expect(Number((await appointment.inputValue()).slice(11, 13))).toBeGreaterThanOrEqual(12)
  await bookingDialog.getByRole('button', { name: 'AM', exact: true }).click()
  expect(Number((await appointment.inputValue()).slice(11, 13))).toBeLessThan(12)
  const face = bookingDialog.locator('[data-pm]')
  await face.scrollIntoViewIfNeeded()
  const box = (await face.boundingBox())!
  await page.mouse.move(box.x + box.width / 2, box.y + 16)
  await page.mouse.down()
  await page.mouse.move(box.x + box.width - 16, box.y + box.height / 2, { steps: 5 })
  await page.mouse.up()
  expect((await appointment.inputValue()).slice(11, 13)).toBe('03')
  await bookingDialog.getByRole('button', { name: 'Chỉnh phút' }).click()
  await face.click({ position: { x: 86, y: 150 } })
  expect(await appointment.inputValue()).toBe(value.slice(0, 11) + '03:30')
  await appointment.fill(value)
  await page.getByLabel('Địa chỉ thực hiện').fill('12 Lê Lợi, Hà Nội')
  await page.getByLabel('Mô tả công việc').fill('Dọn dẹp căn hộ hai phòng ngủ')
  await page.getByRole('button', { name: 'Tiếp tục' }).click()
  await page.getByRole('button', { name: 'Gửi yêu cầu' }).click()
  const error = bookingDialog.getByRole('alert')
  await expect(error).toContainText('đã có lịch hẹn khác')
  await expect(error).toBeFocused()
  await expect(error).toBeInViewport()
  await expect(page.getByRole('dialog', { name: 'Gửi yêu cầu đặt lịch?' })).toBeHidden()
  await expect(appointment).toHaveValue(value)
  await expect(page.getByLabel('Mô tả công việc')).toHaveValue('Dọn dẹp căn hộ hai phòng ngủ')
  await appointment.fill(vietnamInputValue(new Date(Date.now() + 5 * 60 * 60 * 1000)))
  await page.getByRole('button', { name: 'Tiếp tục' }).click()
  await expect(error).toHaveCount(0)
  await page.getByRole('button', { name: 'Gửi yêu cầu' }).click()
  await expect(page.getByRole('dialog', { name: /Đặt lịch dịch vụ/ })).toHaveCount(0)
  expect(bookingBody).toMatchObject({ packageId: 'package-1', address: '12 Lê Lợi, Hà Nội' })
})


test('home grid, dark mode and left navigation adapt to the viewport', async ({ page }) => {
  await page.route('**/api/session', route => route.fulfill({ json: { hasSession: false } }))
  await page.goto('/')
  const cards = page.locator('#services a')
  await expect(cards.first()).toBeVisible()
  for (const [width, columns] of [[1440, 4], [768, 3], [375, 2]]) {
    await page.setViewportSize({ width, height: 860 })
    await expect.poll(() => cards.first().evaluate(card =>
      getComputedStyle(card.parentElement!).gridTemplateColumns.split(' ').length
    )).toBe(columns)
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
  }
  const menu = page.locator('#mobile-navigation')
  for (const reducedMotion of ['no-preference', 'reduce'] as const) {
    await page.emulateMedia({ colorScheme: 'dark', reducedMotion })
    await expect(page.locator('html')).toHaveCSS('color-scheme', 'dark')
    await page.getByRole('button', { name: 'Mở menu' }).click()
    await expect(menu).toBeVisible()
    // The drawer can be visible before its first animation frame finishes.
    await expect.poll(() => menu.evaluate(element => element.getBoundingClientRect().left)).toBe(0)
    await menu.getByRole('button', { name: 'Đóng điều hướng' }).click()
    await expect(menu).toBeHidden()
  }
})
