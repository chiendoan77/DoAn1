"use client";

import Link from "next/link";
import { Headphones, Mail, MapPin } from "lucide-react";
import { supportEmailComposeUrl } from "@/shared/lib/support-links";
import { useCategories } from "@/shared/hooks/use-categories";
import { CategoryIcon } from "@/shared/components/category-icon";
import { Skeleton } from "@/shared/ui/skeleton";

export function Footer() {
  const { categories, loading, error } = useCategories();
  return (
    <footer className="border-t border-border bg-surface">
      <div className="mx-auto grid max-w-[1280px] grid-cols-1 gap-8 px-4 py-10 sm:grid-cols-2 sm:px-6 sm:py-12 lg:grid-cols-4 lg:gap-10">
        <div>
          <Link href="/" className="flex items-center gap-2 text-lg font-bold text-brand-700">
            <span className="grid h-9 w-9 place-items-center rounded-md bg-brand-600 text-lg text-white">n</span>
            nhà tốt
          </Link>
          <p className="mt-4 max-w-xs text-sm leading-6 text-muted">
            Kết nối khách hàng với nhà cung cấp dịch vụ gia đình đáng tin cậy.
          </p>
        </div>
        <div>
          <h2 className="text-sm font-bold text-text">Về Nhà Tốt</h2>
          <div className="mt-4 grid gap-3 text-sm text-muted">
            <Link href="/#services" className="hover:text-brand-700">Giới thiệu dịch vụ</Link>
            <Link href="/register?role=PROVIDER" prefetch={false} className="hover:text-brand-700">Trở thành đối tác</Link>
            <Link href="/notifications" className="hover:text-brand-700">Cập nhật mới</Link>
          </div>
        </div>
        <div>
          <h2 className="text-sm font-bold text-text">Dịch vụ</h2>
          <div className="mt-4 grid gap-3 text-sm text-muted">
            {loading ? <Skeleton className="h-5 w-32" /> : error ? (
              <span role="alert" className="text-danger">Không tải được danh mục dịch vụ.</span>
            ) : categories.map((category) => (
              <Link key={category.id} href={`/services/${encodeURIComponent(category.id)}`} className="flex items-center gap-2 hover:text-brand-700">
                <CategoryIcon icon={category.icon} className="h-4 w-4" />
                {category.name}
              </Link>
            ))}
            <Link href="/history" className="hover:text-brand-700">Lịch hẹn của tôi</Link>
          </div>
        </div>
        <div>
          <h2 className="text-sm font-bold text-text">Hỗ trợ</h2>
          <div className="mt-4 grid gap-3 text-sm text-muted">
            <span className="flex items-center gap-2"><Headphones className="h-4 w-4" /> Hỗ trợ 24/7</span>
            <a href={supportEmailComposeUrl} target="_blank" rel="noopener noreferrer" className="flex items-center gap-2 hover:text-brand-700">
              <Mail className="h-4 w-4" /> support@nhatot.vn
            </a>
            <span className="flex items-center gap-2"><MapPin className="h-4 w-4" /> Hoạt động tại Việt Nam</span>
          </div>
        </div>
      </div>
      <div className="border-t border-border">
        <div className="mx-auto flex max-w-[1280px] flex-col gap-3 px-4 py-5 text-xs text-muted sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <p>© 2026 Nhà Tốt.</p>
          <div className="flex gap-5">
            <Link href="/notifications" className="hover:text-brand-700">Điều khoản</Link>
            <Link href="/notifications" className="hover:text-brand-700">Bảo mật</Link>
          </div>
        </div>
      </div>
    </footer>
  );
}
