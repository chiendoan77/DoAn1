"use client";

import Link from "next/link";

export default function GlobalError({ reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return <html lang="vi"><body style={{ fontFamily: "Be Vietnam Pro, Arial, sans-serif", margin: "0 auto", maxWidth: 720, padding: 32, color: "var(--color-text-secondary)" }}>
    <main id="content-start"><h1>Nhà Tốt đang gặp sự cố</h1><p>Hệ thống chưa thể hiển thị trang này. Hãy thử tải lại.</p>
      <button onClick={reset}>Thử lại</button> <Link href="/">Về trang chủ</Link></main>
  </body></html>;
}
