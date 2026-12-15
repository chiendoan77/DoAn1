import { expect, test, type APIRequestContext } from '@playwright/test'

type LoginResponse = {
  accessToken: string
  account: { id: string }
}

type ProviderResponse = {
  id: string
}

type PackageResponse = {
  id: string
  version: number
}

type MailpitMessageSummary = {
  ID?: string
  [key: string]: unknown
}

type MailpitMessagesResponse = {
  messages?: MailpitMessageSummary[]
}

type MailpitMessage = {
  Text?: string
  HTML?: string
}

const gatewayUrl = process.env.E2E_API_URL ?? 'http://127.0.0.1:8080'
const mailpitUrl = process.env.E2E_MAILPIT_URL ?? 'http://127.0.0.1:8025'

async function postJson<T>(
  api: APIRequestContext,
  path: string,
  data: unknown,
  accessToken?: string,
): Promise<T> {
  const response = await api.post(`${gatewayUrl}${path}`, {
    data,
    headers: accessToken ? { authorization: `Bearer ${accessToken}` } : undefined,
  })
  expect(response.ok(), `POST ${path} returned ${response.status()}`).toBeTruthy()
  return await response.json() as T
}

async function readVerificationCode(api: APIRequestContext, email: string): Promise<string> {
  const listResponse = await api.get(`${mailpitUrl}/api/v1/messages`)
  expect(listResponse.ok(), 'Mailpit message list is unavailable').toBeTruthy()
  const messages = await listResponse.json() as MailpitMessagesResponse
  const matchingMessage = messages.messages?.find((message) =>
    JSON.stringify(message).includes(email),
  )
  if (!matchingMessage?.ID) return ''

  const messageResponse = await api.get(
    `${mailpitUrl}/api/v1/message/${encodeURIComponent(matchingMessage.ID)}`,
  )
  expect(messageResponse.ok(), 'Mailpit verification message is unavailable').toBeTruthy()
  const message = await messageResponse.json() as MailpitMessage
  return `${message.Text ?? ''}\n${message.HTML ?? ''}`.match(/\b\d{8}\b/)?.[0] ?? ''
}

async function waitForVerificationCode(api: APIRequestContext, email: string): Promise<string> {
  let code = ''
  await expect.poll(
    async () => {
      code = await readVerificationCode(api, email)
      return code
    },
    { timeout: 45_000, message: `No verification code arrived for ${email}` },
  ).toMatch(/^\d{8}$/)
  return code
}

test('customer registers, verifies email, logs in, and books an approved service', async ({
  page,
  playwright,
}) => {
  test.setTimeout(180_000)
  const adminEmail = process.env.E2E_ADMIN_EMAIL
  const adminPassword = process.env.E2E_ADMIN_PASSWORD
  expect(adminEmail, 'Set E2E_ADMIN_EMAIL to the bootstrapped Compose admin').toBeTruthy()
  expect(adminPassword, 'Set E2E_ADMIN_PASSWORD to the bootstrapped Compose admin password').toBeTruthy()

  const api = await playwright.request.newContext()
  try {
    const admin = await postJson<LoginResponse>(api, '/api/auth/login', {
      identifier: adminEmail,
      password: adminPassword,
    })

    const suffix = `${Date.now()}${Math.floor(Math.random() * 1_000_000)
      .toString()
      .padStart(6, '0')}`.slice(-12)
    const providerEmail = `e2e-provider-${suffix}@example.com`
    const providerPassword = `E2e!${suffix}Provider`
    const providerPhone = `09${suffix.slice(0, 9)}`
    await postJson(api, '/api/auth/register', {
      email: providerEmail,
      phoneNumber: providerPhone,
      username: `e2e-provider-${suffix}`,
      fullName: `E2E Provider ${suffix}`,
      password: providerPassword,
      role: 'PROVIDER',
    })
    await postJson(api, '/api/auth/email-verification/verify', {
      email: providerEmail,
      code: await waitForVerificationCode(api, providerEmail),
    })
    const providerSession = await postJson<LoginResponse>(api, '/api/auth/login', {
      identifier: providerEmail,
      password: providerPassword,
    })

    const provider = await postJson<ProviderResponse>(
      api,
      '/api/admin/providers',
      {
        identityAccountId: providerSession.account.id,
        fullName: `E2E Provider ${suffix}`,
        categoryIds: ['cleaning'],
        address: 'Hà Nội',
        imageUrl: 'https://example.com/e2e-provider.png',
        description: 'Provider created for the full-stack booking test.',
      },
      admin.accessToken,
    )
    expect(provider.id, 'Admin provider setup returned no provider ID').toBeTruthy()
    const draft = await postJson<PackageResponse>(
      api,
      '/api/provider/packages',
      {
        categoryId: 'cleaning',
        name: `E2E cleaning package ${suffix}`,
        description: 'Package created for the full-stack booking test.',
        price: 250000,
        durationMinutes: 120,
        providerPhone,
      },
      providerSession.accessToken,
    )
    const submitted = await postJson<PackageResponse>(
      api,
      `/api/provider/packages/${draft.id}/submit`,
      { expectedVersion: draft.version },
      providerSession.accessToken,
    )
    await postJson<PackageResponse>(
      api,
      `/api/admin/packages/${draft.id}/approve`,
      { expectedVersion: submitted.version },
      admin.accessToken,
    )

    const customerEmail = `e2e-customer-${suffix}@example.com`
    const customerPassword = `E2e!${suffix}Customer`
    await page.goto('/register')
    await page.getByLabel('Họ và tên').fill(`E2E Customer ${suffix}`)
    await page.getByLabel('Tên đăng nhập').fill(`e2e-customer-${suffix}`)
    await page.getByLabel('Email', { exact: true }).fill(customerEmail)
    await page.getByLabel('Số điện thoại').fill(`08${suffix.slice(1, 10)}`)
    await page.getByLabel('Địa chỉ mặc định để đặt lịch').fill('12 Lê Lợi, Hà Nội')
    await page.getByLabel('Mật khẩu', { exact: true }).fill(customerPassword)
    await page.getByRole('button', { name: 'Tạo tài khoản' }).click()

    await page.getByLabel('Mã xác thực email').fill(
      await waitForVerificationCode(api, customerEmail),
    )
    await page.getByRole('button', { name: 'Xác thực email' }).click()
    await expect(page).toHaveURL(/\/$/)

    const logout = await page.request.post('/api/backend/auth/logout')
    expect(logout.ok(), 'Customer logout endpoint failed').toBeTruthy()
    await page.goto('/login')
    await page.getByLabel('Email hoặc số điện thoại').fill(customerEmail)
    await page.getByLabel('Mật khẩu', { exact: true }).fill(customerPassword)
    await page.getByRole('button', { name: 'Đăng nhập' }).click()
    await expect(page).toHaveURL(/\/$/)

    const providerName = `E2E Provider ${suffix}`
    const packageName = `E2E cleaning package ${suffix}`
    await page.goto('/services/cleaning')
    const providerCard = page.getByRole('button', { name: new RegExp(providerName) })
    await expect(providerCard).toBeVisible()
    await providerCard.click()
    await page.getByRole('button', { name: new RegExp(packageName) }).click()

    const scheduledAt = new Date(Date.now() + 2 * 60 * 60 * 1000)
    scheduledAt.setMinutes(scheduledAt.getMinutes() - scheduledAt.getTimezoneOffset())
    await page.getByLabel('Thời gian hẹn').fill(scheduledAt.toISOString().slice(0, 16))
    await page.getByLabel('Địa chỉ thực hiện').fill('12 Lê Lợi, Hà Nội')
    await page.getByLabel('Mô tả công việc').fill('Dọn dẹp căn hộ cho bài kiểm tra E2E.')
    await page.getByRole('button', { name: 'Tiếp tục' }).click()
    await page.getByRole('button', { name: 'Gửi yêu cầu' }).click()
    await expect(
      page.getByRole('status').getByText('Đã gửi yêu cầu đặt lịch.'),
    ).toBeVisible()
    await expect(page.getByRole('dialog', { name: 'Đặt lịch dịch vụ' })).toHaveCount(0)
    const bookingState = await page.evaluate(async () => {
      const response = await fetch('/api/backend/bookings/mine', { cache: 'no-store' })
      return { status: response.status, bookings: await response.json() }
    })
    expect(bookingState.status).toBe(200)
    expect(bookingState.bookings).toEqual(
      expect.arrayContaining([
        expect.objectContaining({
          packageName,
          providerName,
          status: 'REQUESTED',
        }),
      ]),
    )
  } finally {
    await api.dispose()
  }
})
