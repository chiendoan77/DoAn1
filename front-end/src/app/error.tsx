"use client";

import Link from "next/link";

export default function Error({
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <main id="content-start" className="mx-auto max-w-3xl px-6 py-20">
      <section
        className="empty-art rounded-lg bg-surface p-8 text-center shadow-md"
        role="alert"
      >
        <p className="mb-2 font-semibold text-brand-600">500</p>
        <h1 className="mb-3 text-3xl font-bold">Đã xảy ra lỗi</h1>
        <p className="mb-6 text-[var(--color-muted)]">
          Trang chưa thể tải nội dung. Bạn có thể thử lại hoặc quay về trang
          chủ.
        </p>
        <button className="action primary mr-3" onClick={reset}>
          Thử lại
        </button>{" "}
        <Link className="action secondary" href="/">
          Về trang chủ
        </Link>
      </section>
    </main>
  );
}
