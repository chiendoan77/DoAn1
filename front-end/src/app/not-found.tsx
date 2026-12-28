import Link from "next/link";

export default function NotFound() {
  return (
    <main id="content-start" className="mx-auto max-w-3xl px-6 py-20">
      <section
        className="empty-art rounded-lg bg-surface p-8 text-center shadow-md"
        aria-labelledby="not-found-title"
      >
        <p className="font-semibold text-[var(--color-brand-600)]">404</p>
        <h1 id="not-found-title" className="my-3 text-3xl font-bold">
          Không tìm thấy trang
        </h1>
        <p className="mb-6 text-[var(--color-muted)]">
          Đường dẫn có thể đã thay đổi hoặc không còn tồn tại.
        </p>
        <Link className="action primary" href="/">
          Về trang chủ
        </Link>
      </section>
    </main>
  );
}
