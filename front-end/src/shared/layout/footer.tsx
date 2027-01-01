"use client";

import Link from "next/link";
import { Mail } from "lucide-react";
import { Brand } from "@/shared/components/brand";
import { supportEmailComposeUrl } from "@/shared/utils/support-links";
import type { CategoriesState } from "@/shared/view-model/use-categories";
import { Skeleton } from "@/shared/ui/skeleton";

export function Footer({ catalog }: { catalog: CategoriesState }) {
  const { categories, loading, error } = catalog;
  return (
    <footer className="site-footer">
      <Brand />
      <Link href="/#services">Giới thiệu dịch vụ</Link>
      <details>
        <summary>Dịch vụ</summary>
        <div>
          {loading ? (
            <Skeleton className="h-5 w-32" />
          ) : error ? (
            <span role="alert">Không tải được danh mục dịch vụ.</span>
          ) : (
            categories.map((category) => (
              <Link
                key={category.id}
                href={`/services/${encodeURIComponent(category.id)}`}
              >
                {category.name}
              </Link>
            ))
          )}
        </div>
      </details>
      <Link href="/register?role=PROVIDER" prefetch={false}>
        Trở thành đối tác
      </Link>
      <Link href="/history">Lịch hẹn của tôi</Link>
      <Link href="/notifications">Cập nhật mới</Link>
      <Link href="/notifications">Điều khoản</Link>
      <Link href="/notifications">Bảo mật</Link>
      <a
        href={supportEmailComposeUrl}
        target="_blank"
        rel="noopener noreferrer"
      >
        <Mail size={16} /> support@nhatot.vn
      </a>
    </footer>
  );
}
