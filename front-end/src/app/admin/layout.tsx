"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import {
  CalendarCheck,
  Database,
  LayoutGrid,
  PackageCheck,
  Star,
  UserRound,
  Users,
  Menu,
  X,
} from "lucide-react";
import { ReactNode, useState, useSyncExternalStore } from "react";
import {
  subscribeAdminCounts,
  getAdminCounts,
  getInitialCounts,
} from "@/features/admin/model/admin-socket";

const pendingLabels = {
  providers: "Hồ sơ đăng ký",
  categories: "Danh mục xin thêm",
  packages: "Gói dịch vụ",
  bookings: "Lịch hẹn",
} as const;

const adminNavigation = [
  {
    group: "Duyệt",
    items: [
      { href: "/admin/providers", label: "Hồ sơ", Icon: UserRound },
      { href: "/admin/packages", label: "Gói", Icon: PackageCheck },
      { href: "/admin/reviews", label: "Đánh giá", Icon: Star },
    ],
  },
  {
    group: "Vận hành",
    items: [
      { href: "/admin/bookings", label: "Lịch hẹn", Icon: CalendarCheck },
      { href: "/admin/accounts", label: "Tài khoản", Icon: Users },
      { href: "/admin/categories", label: "Danh mục", Icon: LayoutGrid },
    ],
  },
  {
    group: "Hệ thống",
    items: [{ href: "/admin/backups", label: "Sao lưu", Icon: Database }],
  },
];

export default function AdminLayout({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  const [open, setOpen] = useState(false);
  const { counts, live } = useSyncExternalStore(
    subscribeAdminCounts,
    getAdminCounts,
    getInitialCounts,
  );
  const total =
    counts && Object.values(counts).reduce((sum, count) => sum + count, 0);
  const navigation = (
    <nav aria-label="Điều hướng quản trị" className="grid gap-5 px-3 py-4">
      {adminNavigation.map((section) => (
        <section key={section.group}>
          <h2 className="px-3 text-xs font-bold uppercase tracking-[0.16em] text-muted">
            {section.group}
          </h2>
          <div className="mt-2 grid gap-1">
            {section.items.map(({ href, label, Icon }) => {
              const active = pathname === href;
              return (
                <Link
                  key={href}
                  href={href}
                  aria-current={active ? "page" : undefined}
                  onClick={() => setOpen(false)}
                  className={`flex min-h-10 items-center gap-3 rounded-md px-3 text-sm font-semibold ${
                    active
                      ? "bg-brand-100 text-brand-700"
                      : "text-text-secondary hover:bg-brand-50"
                  }`}
                >
                  <Icon className="h-5 w-5" aria-hidden="true" />
                  {label}
                </Link>
              );
            })}
          </div>
        </section>
      ))}
      <section
        aria-label="Việc chờ duyệt"
        aria-live="polite"
        aria-atomic="true"
        className="rounded-lg border border-border bg-surface px-3 py-3 text-sm"
      >
        <h2 className="flex justify-between font-bold text-text">
          Việc chờ duyệt{" "}
          <span className="tabular-nums text-brand-700">{total ?? "—"}</span>
        </h2>
        {counts && (
          <dl className="mt-2 grid gap-1 text-xs text-text-secondary">
            {(Object.keys(pendingLabels) as (keyof typeof pendingLabels)[]).map(
              (key) => (
                <div key={key} className="flex justify-between gap-1">
                  <dt>{pendingLabels[key]}</dt>
                  <dd className="font-semibold tabular-nums">{counts[key]}</dd>
                </div>
              ),
            )}
          </dl>
        )}
        {!live && (
          <p className="mt-2 text-xs text-muted">
            {counts
              ? "Mất kết nối · Số liệu gần nhất"
              : "Chưa nhận được số liệu"}
          </p>
        )}
      </section>
    </nav>
  );

  return (
    <>
      <div className="flex items-center gap-3 border-b border-border bg-surface px-4 py-2 lg:hidden">
        <button
          type="button"
          aria-label={open ? "Đóng menu quản trị" : "Mở menu quản trị"}
          aria-expanded={open}
          onClick={() => setOpen((value) => !value)}
          className="grid size-10 place-items-center rounded-md border border-border bg-surface text-text shadow-md"
        >
          {open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
        </button>
        <span className="text-sm font-semibold text-text">Quản trị</span>
        <span className="ml-auto text-xs text-text-secondary">
          Chờ duyệt {total ?? "—"}
          {!live && counts && " · Mất kết nối"}
        </span>
      </div>
      <aside className="fixed bottom-0 left-0 top-0 z-40 hidden w-[210px] overflow-y-auto pt-5 border-r border-border bg-surface lg:block">
        {navigation}
      </aside>
      {open && (
        <aside className="fixed bottom-0 left-0 top-[56px] z-50 admin-drawer w-[240px] overflow-y-auto border-r border-border bg-surface shadow-lg lg:hidden">
          {navigation}
        </aside>
      )}
      <div className="admin-content min-w-0 lg:ml-[210px]">{children}</div>
    </>
  );
}
