"use client";

import "./globals.css";
import Link from "next/link";

export default function GlobalError({
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <html lang="vi">
      <body className="mx-auto max-w-xl px-6 py-20 text-center">
        <main
          className="empty-art rounded-lg bg-surface p-8 shadow-md"
          id="content-start"
        >
          <p className="mb-2 font-semibold text-brand-600">500</p>
          <h1 className="text-2xl font-bold">Nhà Tốt đang gặp sự cố</h1>
          <p>Hệ thống chưa thể hiển thị trang này. Hãy thử tải lại.</p>
          <button className="action primary mt-6" onClick={reset}>
            Thử lại
          </button>{" "}
          <Link className="action secondary" href="/">
            Về trang chủ
          </Link>
        </main>
      </body>
    </html>
  );
}
