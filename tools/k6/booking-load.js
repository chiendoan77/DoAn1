import http from 'k6/http'
import { check, sleep } from 'k6'

const baseUrl = __ENV.BASE_URL || 'http://localhost:3000'
export const options = {
  stages: [{ duration: '30s', target: 5 }, { duration: '1m', target: 5 }, { duration: '15s', target: 0 }],
  thresholds: { http_req_failed: ['rate<0.01'], http_req_duration: ['p(95)<1500'] },
}

export default function () {
  const response = http.get(`${baseUrl}/services/cleaning`)
  check(response, { 'booking entry page responds': (res) => res.status >= 200 && res.status < 400 })
  sleep(1)
}
