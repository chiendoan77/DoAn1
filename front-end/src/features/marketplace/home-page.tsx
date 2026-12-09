"use client";

"use client";

import { SiteHeader } from "@/shared/components/site-header";
import { Footer } from "@/shared/layout/footer";
import Link from "next/link";
import { ArrowRight, CalendarCheck, Headphones, ShieldCheck } from "lucide-react";
import { CategoryIcon } from "@/shared/components/category-icon";
import { useCategories } from "@/shared/hooks/use-categories";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import styles from "./home-page.module.css";

export function HomePage() {
  const { categories, loading, error } = useCategories();
  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />

      <section id="content-start" tabIndex={-1} className="scroll-mt-28 border-b border-border bg-surface">
        <div className="mx-auto grid max-w-[1600px] items-center gap-8 px-4 py-10 sm:px-6 sm:py-12 lg:grid-cols-[minmax(0,1.15fr)_minmax(18rem,0.85fr)] lg:gap-12 lg:py-14">
          <div>
            <p className="text-xs font-bold uppercase tracking-[0.16em] text-brand-600">Dịch vụ cho ngôi nhà</p>
            <h1 className="mt-4 max-w-2xl text-[2.5rem] font-bold leading-[1.1] tracking-tight text-text sm:text-5xl">
              Tìm dịch vụ tốt cho <span className="text-brand-600">ngôi nhà của bạn.</span>
            </h1>
            <p className="mt-5 max-w-xl text-base leading-7 text-muted sm:text-lg">
              Chọn dịch vụ, xem nhà cung cấp phù hợp và gửi yêu cầu đặt lịch trong vài bước.
            </p>
            <Link href="#services" className="mt-7 inline-flex min-h-11 items-center gap-2 rounded-md bg-brand-600 px-5 text-sm font-semibold text-white transition-colors hover:bg-brand-700">
              Khám phá dịch vụ <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Link>
          </div>

          <aside aria-label="Thông tin về dịch vụ Nhà Tốt" className="rounded-2xl border border-border bg-bg p-5 sm:p-7">
            <h2 className="text-lg font-bold text-text">Rõ ràng ở từng bước</h2>
            <p className="mt-1 text-sm leading-6 text-muted">Từ lúc chọn dịch vụ đến khi hoàn tất lịch hẹn.</p>
            <ul className="mt-5 grid gap-4">
              <li className="flex items-start gap-3">
                <ShieldCheck className="mt-0.5 h-5 w-5 shrink-0 text-brand-600" aria-hidden="true" />
                <span className="text-sm leading-6 text-text"><strong className="font-semibold">Hồ sơ được xét duyệt</strong><br />Thông tin nhà cung cấp được kiểm tra trước khi hiển thị.</span>
              </li>
              <li className="flex items-start gap-3">
                <CalendarCheck className="mt-0.5 h-5 w-5 shrink-0 text-brand-600" aria-hidden="true" />
                <span className="text-sm leading-6 text-text"><strong className="font-semibold">Đặt lịch chủ động</strong><br />Chọn gói dịch vụ và khung giờ phù hợp với bạn.</span>
              </li>
              <li className="flex items-start gap-3">
                <Headphones className="mt-0.5 h-5 w-5 shrink-0 text-brand-600" aria-hidden="true" />
                <span className="text-sm leading-6 text-text"><strong className="font-semibold">Luôn có kênh hỗ trợ</strong><br />Liên hệ đội ngũ Nhà Tốt khi bạn cần trợ giúp.</span>
              </li>
            </ul>
          </aside>
        </div>
      </section>

      <section id="services" aria-labelledby="services-title" className="mx-auto max-w-[1600px] scroll-mt-24 px-4 py-10 sm:px-6 sm:py-12">
        <div className="mb-5 max-w-2xl">
          <p className="text-xs font-bold uppercase tracking-[0.16em] text-brand-600">Bắt đầu từ nhu cầu của bạn</p>
          <h2 id="services-title" className="mt-2 text-2xl font-bold tracking-tight text-text sm:text-3xl">Danh mục dịch vụ</h2>
          <p className="mt-2 text-sm leading-6 text-muted">Chọn lĩnh vực phù hợp để xem nhà cung cấp và các gói dịch vụ.</p>
        </div>
        {loading ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" role="status" aria-label="Đang tải danh mục">
            {[0, 1, 2].map((item) => <Skeleton key={item} className="h-32" />)}
          </div>
        ) : error ? (
          <p role="alert" className="rounded-md border border-danger/20 bg-danger-bg p-4 text-sm text-danger">{error}</p>
        ) : categories.length ? (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {categories.map((category) => (
              <Link key={category.id} href={`/services/${encodeURIComponent(category.id)}`} aria-label={`${category.name}: ${category.description}`} className={`group ${styles.categoryCard} flex min-h-24 items-start gap-3 rounded-lg p-4`}>
                <CategoryIcon icon={category.icon} className="mt-0.5 h-5 w-5 shrink-0 text-brand-700" aria-hidden="true" />
                <span>
                  <span className="block font-bold text-text transition-colors group-hover:text-brand-700">{category.name}</span>
                  <span className="mt-1.5 block text-sm leading-5 text-muted">{category.description}</span>
                </span>
              </Link>
            ))}
          </div>
        ) : (
          <EmptyState title="Chưa có danh mục dịch vụ" description="Các dịch vụ mới sẽ xuất hiện tại đây." />
        )}
      </section>

      <section aria-labelledby="booking-steps-title" className="mx-auto max-w-[1600px] px-4 pb-14 pt-2 sm:px-6 sm:pb-16">
        <h2 id="booking-steps-title" className="mb-6 text-2xl font-bold tracking-tight text-text sm:text-3xl">Đặt lịch với Nhà Tốt trong 3 bước</h2>
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3 sm:gap-4">
          {[
            ["01", "Chọn dịch vụ", "Tìm theo danh mục, khu vực và nhu cầu."],
            ["02", "Đặt lịch", "Chọn gói, thời gian và địa chỉ thực hiện."],
            ["03", "Nhận xác nhận", "Theo dõi trạng thái và đánh giá sau hoàn thành."],
          ].map(([number, title, description]) => (
            <div key={number} className="flex items-start gap-4 rounded-lg border border-border bg-surface p-5 sm:block sm:p-6">
              <span className="grid h-9 w-9 shrink-0 place-items-center rounded-full bg-brand-100 text-sm font-bold text-brand-700">{number}</span>
              <div>
                <h3 className="sm:mt-5 font-bold text-text">{title}</h3>
                <p className="mt-2 text-sm leading-6 text-muted">{description}</p>
              </div>
            </div>
          ))}
        </div>
      </section>

      <Footer />
    </main>
  );
}
