"use client";

import Link from "next/link";

export default function Error({ reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return <main id="content-start" className="mx-auto max-w-3xl px-6 py-20"><section className="rounded-xl border border-[var(--color-border)] bg-white p-8 shadow-sm" role="alert">
    <h1 className="mb-3 text-3xl font-bold">Đã xảy ra lỗi</h1><p className="mb-6 text-[var(--color-muted)]">Trang chưa thể tải nội dung. Bạn có thể thử lại hoặc quay về trang chủ.</p>
    <button className="mr-3 rounded-lg bg-[var(--color-brand-700)] px-4 py-3 font-semibold text-white" onClick={reset}>Thử lại</button> <Link className="inline-flex rounded-lg border border-[var(--color-border)] px-4 py-3 font-semibold" href="/">Về trang chủ</Link>
  </section></main>;
}
