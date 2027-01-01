import { expect, test } from '@playwright/test'
import { createPrivateKey, randomUUID, sign } from 'node:crypto'
import { verifyAccessToken } from '../../front-end/src/lib/server/verified-session'

type Role = 'CUSTOMER' | 'PROVIDER' | 'ADMIN'

function createAccessToken(role: Role) {
  const privateKeyBase64 = process.env.SCREENSHOT_JWT_PRIVATE_KEY_BASE64
  if (!privateKeyBase64) throw new Error('Screenshot signing key was not initialized.')
  const encode = (value: string) => Buffer.from(value).toString('base64url')
  const unsigned = [
    encode(JSON.stringify({ alg: 'RS256', typ: 'JWT' })),
    encode(JSON.stringify({
      sub: randomUUID(),
      iss: 'doan1-identity',
      aud: 'doan1-platform',
      role,
      exp: Math.floor(Date.now() / 1000) + 3600,
    })),
  ].join('.')
  const privateKey = createPrivateKey({
    key: Buffer.from(privateKeyBase64, 'base64'),
    format: 'der',
    type: 'pkcs8',
  })
  return `${unsigned}.${sign('RSA-SHA256', Buffer.from(unsigned), privateKey).toString('base64url')}`
}

const provider = (id: string, fullName: string, address: string, rating: number) => ({
  id,
  fullName,
  categoryIds: ['cleaning'],
  categories: [{ id: 'cleaning', status: 'APPROVED', rejectionReason: null }],
  address,
  imageUrl: '',
  description: 'Đội ngũ tận tâm, làm việc đúng giờ và có đầy đủ dụng cụ chuyên nghiệp.',
  status: 'APPROVED',
  rating,
  reviewCount: 24,
  demoData: false,
})

test('capture all requested customer and admin screens', async ({ page }) => {
  test.setTimeout(120_000)

  let currentRole: Role = 'CUSTOMER'
  async function setRole(role: Role) {
    currentRole = role
    const token = createAccessToken(role)
    const publicKeyBase64 = process.env.JWT_PUBLIC_KEY_BASE64
    if (!publicKeyBase64) throw new Error('Screenshot verification key was not initialized.')
    const session = verifyAccessToken(token, publicKeyBase64)
    if (!session || session.role !== role || session.expired) {
      throw new Error('Screenshot access token does not match its verification key.')
    }
    await page.context().addCookies([{
      name: 'nhatot_session',
      value: token,
      url: 'http://localhost:3000',
      httpOnly: true,
      sameSite: 'Lax',
    }])
  }

  const providers = [
    provider('provider-1', 'Minh Nguyễn', 'Ba Đình, Hà Nội', 4.9),
    provider('provider-2', 'Lan Trần', 'Cầu Giấy, Hà Nội', 4.8),
    provider('provider-3', 'Huy Phạm', 'Đống Đa, Hà Nội', 4.7),
  ]
  const adminProvider = {
    ...provider('provider-admin-1', 'Trần Bình', 'Ba Đình, Hà Nội', 4.8),
    suspended: false,
  }
  const providerAccount = {
    id: 'provider-account-1',
    email: 'provider@example.com',
    username: 'provider',
    fullName: 'Trần Bình',
    role: 'PROVIDER',
    status: 'ACTIVE',
    createdAt: '2026-01-15T10:00:00Z',
  }
  const serviceCategories = [
    { id: 'cleaning', name: 'Dọn dẹp nhà', description: 'Dịch vụ vệ sinh nhà ở.', icon: 'sparkles', displayOrder: 1, active: true },
    { id: 'repair', name: 'Sửa chữa gia đình', description: 'Dịch vụ sửa chữa trong nhà.', icon: 'wrench', displayOrder: 2, active: true },
    { id: 'dieu-hoa', name: 'Điện lạnh', description: 'Lắp đặt và bảo trì thiết bị điện lạnh.', icon: 'snowflake', displayOrder: 3, active: true },
    { id: 'plumbing', name: 'Điện nước', description: 'Sửa chữa điện nước trong nhà.', icon: 'house', displayOrder: 4, active: true },
  ]
  const adminCategories = [
    ...serviceCategories,
    { id: 'garden-care', name: 'Chăm sóc sân vườn', description: 'Dịch vụ chăm sóc sân vườn.', icon: 'leaf', displayOrder: 5, active: false },
  ]
  const providerProfile = {
    ...provider('provider-account-1', 'Trần Bình', 'Ba Đình, Hà Nội', 4.8),
    categoryIds: ['cleaning', 'repair', 'plumbing'],
    categories: [
      { id: 'cleaning', status: 'APPROVED', rejectionReason: null },
      { id: 'repair', status: 'PENDING', rejectionReason: null },
      { id: 'plumbing', status: 'REJECTED', rejectionReason: 'Vui lòng bổ sung chứng chỉ chuyên môn.' },
    ],
    imageUrl: '',
    status: 'APPROVED',
  }
  const historyBooking = {
    id: 'booking-customer-1',
    categoryId: 'cleaning',
    categoryName: 'Dọn dẹp nhà',
    packageId: 'package-1',
    packageName: 'Gói tổng vệ sinh căn hộ',
    packagePrice: 650000,
    packageDurationMinutes: 240,
    providerProfileId: 'provider-account-1',
    providerName: 'Trần Bình',
    customerName: 'Lan Nguyễn',
    scheduledAt: '2026-12-05T09:00:00',
    address: 'Số 18, ngõ 42 Giang Văn Minh, Ba Đình, Hà Nội',
    description: 'Tổng vệ sinh căn hộ 2 phòng ngủ.',
    status: 'ACCEPTED',
    createdAt: '2026-12-01T08:00:00Z',
  }
  const adminBooking = { ...historyBooking, id: 'booking-admin-1', status: 'PENDING_ADMIN_REVIEW' }
  const review = {
    id: 'review-1',
    bookingId: historyBooking.id,
    reviewerRole: 'CUSTOMER',
    targetRole: 'PROVIDER',
    rating: 5,
    comment: 'Đúng giờ, làm việc cẩn thận và sạch sẽ.',
    createdAt: '2026-12-01T10:00:00Z',
    reviewerAccountId: 'customer-account-1',
    targetId: 'provider-account-1',
    hidden: false,
    hiddenReason: null,
  }

  await page.addInitScript(() => {
    const style = document.createElement('style')
    style.textContent = 'nextjs-portal { display: none !important; }'
    document.addEventListener('DOMContentLoaded', () => document.head.append(style), { once: true })
  })

  await page.route('**/*', async (route) => {
    const url = new URL(route.request().url())
    if (!url.pathname.startsWith('/api/backend/')) return route.continue()

    if (url.pathname.endsWith('/admin/backups') || url.pathname.endsWith('/admin/backups/binlogs')) {
      return route.fulfill({ json: { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20 } })
    }
    if (url.pathname.endsWith('/admin/backups/status')) return route.fulfill({ json: {} })
    if (url.pathname.endsWith('/admin/backups/drill/latest')) return route.fulfill({ json: { status: 'NONE', steps: [] } })
    if (url.pathname.endsWith('/admin/backups/logs')) {
      return route.fulfill({ json: { entries: [], lastSeq: 0, bufferStartSeq: 0 } })
    }

    if (url.pathname.endsWith('/me')) {
      return route.fulfill({ json: {
        id: 'account-1',
        email: currentRole === 'ADMIN' ? 'admin@example.com' : currentRole === 'PROVIDER' ? 'provider@example.com' : 'lan@example.com',
        username: currentRole === 'ADMIN' ? 'admin' : currentRole === 'PROVIDER' ? 'provider' : 'lannguyen',
        fullName: currentRole === 'ADMIN' ? 'Quản trị viên' : currentRole === 'PROVIDER' ? 'Trần Bình' : 'Lan Nguyễn',
        phoneNumber: '0901234567',
        role: currentRole,
      } })
    }

    if (url.pathname.endsWith('/bookings/mine')) return route.fulfill({ json: [historyBooking] })
    if (url.pathname.endsWith('/reviews/mine')) return route.fulfill({ json: [] })

    if (url.pathname.includes('/customer/profile')) {
      return route.fulfill({ json: {
        displayName: 'Lan Nguyễn',
        phoneNumber: '0901234567',
        defaultAddress: 'Số 18, ngõ 42 Giang Văn Minh, Ba Đình, Hà Nội',
      } })
    }

    if (url.pathname === '/api/backend/catalog/categories') {
      return route.fulfill({ json: serviceCategories })
    }

    if (url.pathname.includes('/services/cleaning/providers/page')) {
      return route.fulfill({ json: { content: providers, totalElements: providers.length, totalPages: 1, size: 12, number: 0 } })
    }

    if (url.pathname.includes('/catalog/packages') || url.pathname.endsWith('/provider/packages/my')) {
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

    if (url.pathname === '/api/backend/admin/reviews') return route.fulfill({ json: [review] })
    if (url.pathname === '/api/backend/admin/bookings') return route.fulfill({ json: [adminBooking] })
    if (url.pathname === '/api/backend/admin/categories') return route.fulfill({ json: adminCategories })
    if (url.pathname === '/api/backend/provider/profile') return route.fulfill({ json: providerProfile })
    if (url.pathname.includes('/admin/providers/category-requests')) {
      return route.fulfill({ json: {
        content: [
          { providerId: 'provider-account-1', providerName: 'Trần Bình', identityAccountId: 'provider-account-1', categoryId: 'repair', status: 'PENDING', rejectionReason: null, requestedAt: '2026-12-03T08:30:00Z' },
          { providerId: 'provider-admin-1', providerName: 'Minh Nguyễn', identityAccountId: 'provider-account-2', categoryId: 'dieu-hoa', status: 'PENDING', rejectionReason: null, requestedAt: '2026-12-03T10:15:00Z' },
        ],
        totalElements: 2,
        totalPages: 1,
        size: 20,
        number: 0,
      } })
    }

    if (url.pathname.endsWith('/admin/providers/pending')) {
      return route.fulfill({ json: [
        { ...provider('pending-1', 'Hương Lê', 'Tây Hồ, Hà Nội', 0), categories: [{ id: 'cleaning', name: 'Dọn dẹp nhà', description: '' }, { id: 'repair', name: 'Sửa chữa gia đình', description: '' }], status: 'PENDING', description: 'Dịch vụ vệ sinh nhà ở và căn hộ theo lịch hẹn. Có đội ngũ 5 nhân viên, cung cấp dụng cụ và hóa chất an toàn.' },
        { ...provider('pending-2', 'Tuấn Đỗ', 'Thanh Xuân, Hà Nội', 0), categories: [{ id: 'repair', name: 'Sửa chữa gia đình', description: '' }], status: 'PENDING', description: 'Nhận sửa chữa điện nước, lắp đặt thiết bị và xử lý các hạng mục nhỏ trong gia đình.' },
      ] })
    }

    if (url.pathname === '/api/backend/admin/providers' && route.request().method() === 'GET') {
      return route.fulfill({ json: { content: [adminProvider], totalElements: 1, totalPages: 1, size: 20, number: 0 } })
    }

    if (url.pathname === '/api/backend/admin/users') {
      return route.fulfill({ json: { content: [providerAccount], totalElements: 1, totalPages: 1, size: 100, number: 0 } })
    }

    if (url.pathname === '/api/backend/services/categories') {
      return route.fulfill({ json: serviceCategories })
    }

    return route.fulfill({ json: [] })
  })

  await page.goto('/')
  await expect(page.locator('#main-content:visible').first()).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/home.png', fullPage: true })

  await page.goto('/services/cleaning')
  await expect(page.getByRole('heading', { name: 'Dọn dẹp nhà gần bạn' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Chọn nhà cung cấp' }).first()).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/service-category.png', fullPage: true })

  await setRole('CUSTOMER')
  await page.reload()
  await page.getByRole('button', { name: 'Chọn nhà cung cấp' }).first().click()
  await page.getByRole('button', { name: 'Chọn gói này' }).click()
  const appointment = new Date(Date.now() + 3 * 24 * 60 * 60 * 1000)
  appointment.setHours(9, 0, 0, 0)
  appointment.setMinutes(appointment.getMinutes() - appointment.getTimezoneOffset())
  await page.getByLabel('Thời gian hẹn').fill(appointment.toISOString().slice(0, 16))
  await page.getByLabel('Địa chỉ thực hiện').fill('Số 18, ngõ 42 Giang Văn Minh, Ba Đình, Hà Nội')
  await page.getByLabel('Mô tả công việc').fill('Tổng vệ sinh căn hộ 2 phòng ngủ, ưu tiên làm sạch khu vực bếp và ban công.')
  await expect(page.getByRole('dialog', { name: 'Đặt lịch dịch vụ' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/booking-dialog.png' })

  await page.goto('/register')
  await expect(page.getByRole('heading', { name: 'Tạo tài khoản' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/register.png', fullPage: true })

  await page.goto('/login')
  await expect(page.getByRole('heading', { name: 'Đăng nhập' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/login.png', fullPage: true })

  await setRole('ADMIN')
  await page.goto('/admin/providers')
  await expect(page.getByRole('heading', { name: 'Quản lý nhà cung cấp' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Hương Lê' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-provider-approval.png', fullPage: true })

  await page.getByRole('button', { name: 'Duyệt hồ sơ' }).first().click()
  await expect(page.getByRole('heading', { name: /Duyệt hồ sơ.*Hương Lê/ })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-provider-approval-confirm.png' })
  await page.getByRole('dialog').getByRole('button', { name: 'Hủy' }).click()

  await page.getByRole('tab', { name: 'Yêu cầu danh mục' }).click()
  await expect(page.getByText('Duyệt hoặc từ chối từng danh mục độc lập với trạng thái hồ sơ.')).toBeVisible()
  await expect(page.getByText('Trần Bình').last()).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-provider-category-requests.png', fullPage: true })

  await page.goto('/admin/categories')
  await expect(page.getByRole('heading', { name: 'Danh mục dịch vụ' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Chăm sóc sân vườn' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-categories.png', fullPage: true })

  await page.goto('/admin/reviews')
  await expect(page.getByRole('heading', { name: 'Kiểm duyệt đánh giá' })).toBeVisible()
  await expect(page.getByText('Đúng giờ, làm việc cẩn thận và sạch sẽ.')).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-reviews.png', fullPage: true })

  await page.goto('/admin/accounts')
  await expect(page.getByRole('heading', { name: 'Quản lý tài khoản' })).toBeVisible()
  await expect(page.getByText('provider@example.com')).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-accounts.png', fullPage: true })

  await page.goto('/admin/bookings')
  await expect(page.getByRole('heading', { name: 'Tra cứu lịch hẹn' })).toBeVisible()
  await expect(page.getByText('Trần Bình').first()).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-bookings.png', fullPage: true })

  await setRole('CUSTOMER')
  await page.goto('/history')
  await expect(page.getByRole('heading', { name: 'Lịch sử hoạt động' })).toBeVisible()
  await expect(page.getByText('Tổng vệ sinh căn hộ 2 phòng ngủ.')).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/history.png', fullPage: true })

  await setRole('PROVIDER')
  await page.goto('/provider-dashboard/profile')
  await expect(page.getByRole('heading', { name: 'Hồ sơ nhà cung cấp', exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Lưu và gửi duyệt lại' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/provider-profile.png', fullPage: true })

  await page.goto('/forgot-password')
  await expect(page.getByRole('heading', { name: 'Quên mật khẩu?' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/forgot-password.png', fullPage: true })

  await setRole('ADMIN')
  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto('/admin/backups')
  await expect(page.getByRole('heading', { name: 'Sao lưu và khôi phục dữ liệu' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-backups-375.png', fullPage: true })

  await page.setViewportSize({ width: 768, height: 1024 })
  await page.goto('/admin/backups')
  await expect(page.getByRole('heading', { name: 'Sao lưu và khôi phục dữ liệu' })).toBeVisible()
  await page.screenshot({ path: '../docs/screenshots/admin-backups-768.png', fullPage: true })
})
