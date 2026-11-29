import { expect, test } from '@playwright/test'

const provider = (id: string, fullName: string, address: string, rating: number) => ({
  id,
  fullName,
  categoryIds: ['cleaning'],
  categories: [{ id: 'cleaning', name: 'Dọn dẹp nhà', description: 'Dọn dẹp nhà ở' }],
  address,
  imageUrl: '',
  description: 'Đội ngũ tận tâm, làm việc đúng giờ và có đầy đủ dụng cụ chuyên nghiệp.',
  status: 'APPROVED',
  rating,
  reviewCount: 24,
  demoData: false,
})

test('capture all requested customer and admin screens', async ({ page }) => {
  let currentRole: 'CUSTOMER' | 'ADMIN' = 'CUSTOMER'
  const providers = [
    provider('provider-1', 'Minh Nguyễn', 'Ba Đình, Hà Nội', 4.9),
    provider('provider-2', 'Lan Trần', 'Cầu Giấy, Hà Nội', 4.8),
    provider('provider-3', 'Huy Phạm', 'Đống Đa, Hà Nội', 4.7),
  ]

  await page.route('**/*', async (route) => {
    const url = new URL(route.request().url())
    if (!url.pathname.startsWith('/api/backend/')) return route.continue()

    if (url.pathname.endsWith('/me')) {
      return route.fulfill({ json: {
        id: 'account-1',
        email: currentRole === 'ADMIN' ? 'admin@example.com' : 'lan@example.com',
        username: currentRole === 'ADMIN' ? 'admin' : 'lannguyen',
        fullName: currentRole === 'ADMIN' ? 'Quản trị viên' : 'Lan Nguyễn',
        phoneNumber: '0901234567',
        role: currentRole,
      } })
    }

    if (url.pathname.includes('/customer/profile')) {
      return route.fulfill({ json: {
        displayName: 'Lan Nguyễn',
        phoneNumber: '0901234567',
        defaultAddress: 'Số 18, ngõ 42 Giang Văn Minh, Ba Đình, Hà Nội',
      } })
    }

    if (url.pathname.includes('/services/cleaning/providers/page')) {
      return route.fulfill({ json: { content: providers, totalElements: providers.length, totalPages: 1, size: 12, number: 0 } })
    }

    if (url.pathname.includes('/catalog/packages')) {
      return route.fulfill({ json: {
        content: providers.map((item, index) => ({
          id: `package-${index + 1}`,
          providerId: item.id,
          providerPhone: '0901234567',
          name: index === 0 ? 'Gói tổng vệ sinh căn hộ' : 'Gói dọn dẹp tiêu chuẩn',
          description: 'Lau dọn phòng khách, phòng ngủ, bếp và nhà vệ sinh.',
          price: index === 0 ? 650000 : 350000,
          durationMinutes: index === 0 ? 240 : 150,
          categoryId: 'cleaning',
          status: 'APPROVED',
        })),
        totalElements: providers.length,
        totalPages: 1,
        size: 8,
        number: 0,
      } })
    }

    if (url.pathname.endsWith('/admin/providers/pending')) {
      return route.fulfill({ json: [
        { ...provider('pending-1', 'Hương Lê', 'Tây Hồ, Hà Nội', 0), categories: [{ id: 'cleaning', name: 'Dọn dẹp nhà', description: '' }, { id: 'repair', name: 'Sửa chữa gia đình', description: '' }], status: 'PENDING', description: 'Dịch vụ vệ sinh nhà ở và căn hộ theo lịch hẹn. Có đội ngũ 5 nhân viên, cung cấp dụng cụ và hóa chất an toàn.' },
        { ...provider('pending-2', 'Tuấn Đỗ', 'Thanh Xuân, Hà Nội', 0), categories: [{ id: 'repair', name: 'Sửa chữa gia đình', description: '' }], status: 'PENDING', description: 'Nhận sửa chữa điện nước, lắp đặt thiết bị và xử lý các hạng mục nhỏ trong gia đình.' },
      ] })
    }

    return route.fulfill({ json: [] })
  })

  await page.goto('/')
  await expect(page.locator('main')).toBeVisible()
  await page.addStyleTag({ content: 'nextjs-portal { display: none !important; }' })
  await page.screenshot({ path: '../docs/screenshots/home.png', fullPage: true })

  await page.goto('/services/cleaning')
  await expect(page.getByRole('heading', { name: 'Dọn dẹp nhà gần bạn' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Chọn nhà cung cấp' }).first()).toBeVisible()
  await page.addStyleTag({ content: 'nextjs-portal { display: none !important; }' })
  await page.screenshot({ path: '../docs/screenshots/service-category.png', fullPage: true })

  await page.getByRole('button', { name: 'Chọn nhà cung cấp' }).first().click()
  await page.getByRole('button', { name: 'Chọn gói này' }).click()
  const appointment = new Date(Date.now() + 3 * 24 * 60 * 60 * 1000)
  appointment.setHours(9, 0, 0, 0)
  appointment.setMinutes(appointment.getMinutes() - appointment.getTimezoneOffset())
  await page.getByLabel('Thời gian hẹn').fill(appointment.toISOString().slice(0, 16))
  await page.getByLabel('Địa chỉ thực hiện').fill('Số 18, ngõ 42 Giang Văn Minh, Ba Đình, Hà Nội')
  await page.getByLabel('Mô tả công việc').fill('Tổng vệ sinh căn hộ 2 phòng ngủ, ưu tiên làm sạch khu vực bếp và ban công.')
  await expect(page.getByRole('dialog', { name: 'Đặt lịch dịch vụ' })).toBeVisible()
  await page.addStyleTag({ content: 'nextjs-portal { display: none !important; }' })
  await page.screenshot({ path: '../docs/screenshots/booking-dialog.png' })

  await page.goto('/register')
  await expect(page.getByRole('heading', { name: 'Tạo tài khoản' })).toBeVisible()
  await page.addStyleTag({ content: 'nextjs-portal { display: none !important; }' })
  await page.screenshot({ path: '../docs/screenshots/register.png', fullPage: true })

  await page.goto('/login')
  await expect(page.getByRole('heading', { name: 'Đăng nhập' })).toBeVisible()
  await page.addStyleTag({ content: 'nextjs-portal { display: none !important; }' })
  await page.screenshot({ path: '../docs/screenshots/login.png', fullPage: true })

  currentRole = 'ADMIN'
  await page.goto('/admin/providers')
  await expect(page.getByRole('heading', { name: 'Duyệt hồ sơ nhà cung cấp' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Hương Lê' })).toBeVisible()
  await page.addStyleTag({ content: 'nextjs-portal { display: none !important; }' })
  await page.screenshot({ path: '../docs/screenshots/admin-provider-approval.png', fullPage: true })

  await page.getByRole('button', { name: 'Duyệt hồ sơ' }).first().click()
  await expect(page.getByRole('heading', { name: 'Duyệt hồ sơ "Hương Lê"?' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-provider-approval-confirm.png' })
})
