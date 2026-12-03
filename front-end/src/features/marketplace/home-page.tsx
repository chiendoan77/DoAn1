"use client";

"use client";

import { SiteHeader } from "@/shared/components/site-header";
import { Footer } from "@/shared/layout/footer";
import Link from "next/link";
import { CategoryIcon } from "@/shared/components/category-icon";
import { useCategories } from "@/shared/hooks/use-categories";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";

export function HomePage() {
  const { categories, loading, error } = useCategories();
  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />

      <section id="services" className="border-b border-border bg-surface">
        <div className="mx-auto flex min-h-[360px] max-w-[1280px] items-center px-6 py-12">
          <div className="max-w-3xl">
            <h1 className="max-w-2xl text-5xl font-bold leading-[1.12] text-text">
              Tìm dịch vụ tốt cho <span className="text-brand-600">ngôi nhà của bạn</span>
            </h1>
            <p className="mt-5 max-w-xl text-base leading-7 text-muted">
              Chọn dịch vụ, xem nhà cung cấp phù hợp và gửi yêu cầu đặt lịch trong vài bước.
            </p>
          </div>
        </div>
      </section>

      <section className="mx-auto max-w-[1280px] px-6 py-12">
        <h2 className="mb-6 text-2xl font-bold text-text">Danh mục dịch vụ</h2>
        {loading ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" role="status" aria-label="Đang tải danh mục">
            {[0, 1, 2].map((item) => <Skeleton key={item} className="h-32" />)}
          </div>
        ) : error ? (
          <p role="alert" className="rounded-md border border-danger/20 bg-danger-bg p-4 text-sm text-danger">{error}</p>
        ) : categories.length ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {categories.map((category) => (
              <Link key={category.id} href={`/services/${encodeURIComponent(category.id)}`} className="flex min-h-32 items-start gap-4 rounded-lg border border-border bg-surface p-5 hover:border-brand-500">
                <CategoryIcon icon={category.icon} className="mt-1 h-6 w-6 shrink-0 text-brand-700" aria-hidden="true" />
                <span>
                  <span className="block font-bold text-text">{category.name}</span>
                  <span className="mt-2 block text-sm leading-6 text-muted">{category.description}</span>
                </span>
              </Link>
            ))}
          </div>
        ) : (
          <EmptyState title="Chưa có danh mục dịch vụ" description="Các dịch vụ mới sẽ xuất hiện tại đây." />
        )}
      </section>

      <section className="mx-auto max-w-[1280px] px-6 py-12">
        <h2 className="mb-6 text-2xl font-bold text-text">Đặt lịch với Nhà Tốt trong 3 bước</h2>
        <div className="grid grid-cols-3 gap-4">
          {[
            ["01", "Chọn dịch vụ", "Tìm theo danh mục, khu vực và nhu cầu."],
            ["02", "Đặt lịch", "Chọn gói, thời gian và địa chỉ thực hiện."],
            ["03", "Nhận xác nhận", "Theo dõi trạng thái và đánh giá sau hoàn thành."],
          ].map(([number, title, description]) => (
            <div key={number} className="rounded-lg border border-border bg-surface p-6">
              <span className="grid h-9 w-9 place-items-center rounded-full bg-brand-100 text-sm font-bold text-brand-700">{number}</span>
              <h3 className="mt-5 font-bold text-text">{title}</h3>
              <p className="mt-2 text-sm leading-6 text-muted">{description}</p>
            </div>
          ))}
        </div>
      </section>

      <Footer />
    </main>
  );
}
