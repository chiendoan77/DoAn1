.PHONY: up down logs test-backend test-frontend lint keys

up:
	docker compose up --build -d

down:
	docker compose down

logs:
	docker compose logs -f

test-backend:
	cd back-end && mvn test

test-frontend:
	cd front-end && npm ci && npm run lint && npm run typecheck && npm test && npm run build

lint:
	cd front-end && npm run lint

keys:
	sh scripts/generate-jwt-keys.sh
