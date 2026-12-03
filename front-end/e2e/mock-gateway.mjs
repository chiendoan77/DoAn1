import { createServer } from 'node:http'

const categories = JSON.stringify([
  {
    id: 'cleaning',
    name: 'Dọn dẹp nhà',
    description: 'Dịch vụ dọn dẹp nhà',
    icon: 'sparkles',
    displayOrder: 1,
    active: true,
  },
  {
    id: 'repair',
    name: 'Sửa chữa gia đình',
    description: 'Dịch vụ sửa chữa trong nhà',
    icon: 'wrench',
    displayOrder: 2,
    active: true,
  },
  {
    id: 'dieu-hoa',
    name: 'Điện lạnh',
    description: 'Lắp đặt và bảo trì thiết bị điện lạnh',
    icon: 'snowflake',
    displayOrder: 3,
    active: true,
  },
])

const server = createServer((request, response) => {
  if (request.url === '/health') {
    response.writeHead(200)
    response.end('ok')
    return
  }

  if (request.method === 'GET' && request.url === '/api/catalog/categories') {
    response.writeHead(200, { 'Content-Type': 'application/json' })
    response.end(categories)
    return
  }

  response.writeHead(404)
  response.end()
})

server.listen(18080, '127.0.0.1')
