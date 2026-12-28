import Link from "next/link";

export function Brand() {
  return (
    <Link href="/" aria-label="Nhà Tốt - Trang chủ" className="brand">
      <svg
        viewBox="0 0 80 78"
        fill="none"
        stroke="currentColor"
        strokeWidth="3.3"
        strokeLinejoin="round"
        strokeLinecap="round"
        aria-hidden="true"
      >
        <path d="M3 32 35 5q5-4 10 0l32 27H3v29a14 14 0 0 0 14 14h45l15-15V32M3 44h74M25 26v12m30-12v12M62 75V60h15" />
        <path
          d="M15 51h4v4h-4zm11 0h4v4h-4zM15 61h4v4h-4zm11 0h4v4h-4zm8 6c9-2 7-13 16-10l10-10q4-1 3 3L52 61q-3 9-18 6Z"
          stroke="none"
          fill="currentColor"
        />
      </svg>
      NhàTốt
    </Link>
  );
}
