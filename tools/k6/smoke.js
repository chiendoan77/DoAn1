import http from 'k6/http'
import { check, sleep } from 'k6'

const baseUrl = __ENV.BASE_URL || 'http://localhost:3000'
export const options = { vus: 1, iterations: 1, thresholds: { http_req_failed: ['rate<0.01'], http_req_duration: ['p(95)<2000'] } }

export default function () {
  const response = http.get(`${baseUrl}/`)
  check(response, { 'home responds successfully': (res) => res.status >= 200 && res.status < 400 })
  sleep(1)
}
