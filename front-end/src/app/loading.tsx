export default function Loading() {
  return (
    <main
      id="content-start"
      className="mx-auto max-w-6xl px-6 py-10"
      aria-busy="true"
      aria-live="polite"
    >
      <p className="mb-4 text-[var(--color-muted)]" role="status">
        Đang tải nội dung…
      </p>
      <div
        className="h-48 animate-pulse rounded-xl bg-gray-200"
        aria-hidden="true"
      />
    </main>
  );
}
