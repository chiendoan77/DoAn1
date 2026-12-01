# Nhà Tốt — Frontend

Next.js App Router application using TypeScript and Tailwind CSS.

## Run locally

To start the frontend, API Gateway, all backend services and MySQL together, start Docker Desktop and run from the repository root:

```powershell
docker compose up --build
```

Open `http://localhost:3000`. The Next.js BFF calls the Gateway inside the Docker network; the optional host Gateway address is `http://localhost:8080`.

For frontend-only development, Node.js 22+ and npm are required:

```powershell
cd front-end
npm ci
npm run dev
```

Set `API_GATEWAY_URL=http://localhost:8080` and `JWT_PUBLIC_KEY_BASE64` when running the frontend outside Docker. Copy the public key value from the root `.env` (see `.env.example`); the proxy uses it to verify protected page sessions. The key is public and must never be the JWT signing/private key. Docker Compose passes this variable to the frontend automatically. Run `npm run lint`, `npm run typecheck`, and `npm run build` before submitting changes.

The browser uses the Next.js BFF and HttpOnly session cookies; do not put service API keys or JWT signing keys in frontend configuration. For direct client/server integrations, use the public Gateway contract in [`../docs/API_INTEGRATION_GUIDE.md`](../docs/API_INTEGRATION_GUIDE.md). See [`../docs/DEVELOPMENT_GUIDE.md`](../docs/DEVELOPMENT_GUIDE.md) for all commands and [`../docs/DEVELOPMENT_STATUS.md`](../docs/DEVELOPMENT_STATUS.md) for verified limitations.
