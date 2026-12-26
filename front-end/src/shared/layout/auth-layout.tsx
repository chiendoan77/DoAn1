import Link from "next/link";
import { ReactNode } from "react";
import { Brand } from "@/shared/components/brand";
import { ServiceArt } from "@/shared/components/service-art";

type Props = {
  title: string;
  eyebrow: string;
  description: string;
  children: ReactNode;
  compact?: boolean;
};

export function AuthLayout({
  title,
  eyebrow,
  description,
  children,
  compact = false,
}: Props) {
  return (
    <main
      id="main-content"
      className="grid min-h-screen grid-cols-1 bg-surface auth-layout lg:grid-cols-2"
    >
      <section className="relative flex min-h-screen flex-col bg-surface px-6 py-5 sm:px-10 lg:px-12 xl:px-16">
        <header className="flex h-12 items-center justify-between">
          <Brand />
          <Link
            href="/"
            className="min-h-11 items-center text-sm font-semibold text-muted hover:text-brand-700 lg:inline-flex"
          >
            Về trang chủ
          </Link>
        </header>

        <div
          id="content-start"
          tabIndex={-1}
          className={`mx-auto flex w-full max-w-[480px] flex-1 flex-col justify-center ${compact ? "py-2" : "py-6"}`}
        >
          <p className="text-sm font-bold uppercase tracking-[0.16em] text-brand-600">
            {eyebrow}
          </p>
          <h1 className="mt-2 text-[32px] font-bold leading-tight text-text">
            {title}
          </h1>
          <p className="mt-2 text-base leading-7 text-muted">{description}</p>
          <div className={compact ? "mt-5" : "mt-6"}>{children}</div>
        </div>
      </section>

      <aside className="auth-art hidden lg:grid">
        <div className="relative aspect-[4/3] w-full">
          <ServiceArt sizes="50vw" />
        </div>
        <h2>Chăm sóc nhà cửa theo lịch của bạn</h2>
        <p>
          Chọn người cung cấp dịch vụ, hẹn giờ và theo dõi lịch hẹn ngay trên
          NhàTốt.
        </p>
      </aside>
    </main>
  );
}
