# Frontend documentation

Frontend dùng Next.js App Router, React và TypeScript trong `front-end/`; không phải Angular. `src/app/` giữ route/BFF, `src/features/` nhóm màn hình theo auth, admin, booking và marketplace, `src/shared/components/` chứa UI dùng chung, còn `src/lib/` giữ API client/DTO. Có landing/package browse, auth, provider application, booking từ package, customer profile/history/review, in-app notifications và Admin moderation qua BFF.

Marketplace là tên nhóm màn hình frontend (`front-end/src/features/marketplace`), không phải backend service hay API owner. Provider profile thuộc Profile, category/package thuộc Catalog, booking thuộc Booking và review thuộc Review. Xem [REQUIREMENTS](./REQUIREMENTS.md), [ARCHITECTURE](./ARCHITECTURE.md), [API_INTEGRATION](./API_INTEGRATION.md) và [UI_DESIGN](./UI_DESIGN.md).
