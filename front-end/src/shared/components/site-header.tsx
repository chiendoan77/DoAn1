"use client";

/* eslint-disable @next/next/no-img-element */
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import {
  Bell,
  CalendarCheck,
  ChevronDown,
  Database,
  Headphones,
  LayoutGrid,
  LogOut,
  Menu,
  PackageCheck,
  Star,
  UserRound,
  Users,
  X,
} from "lucide-react";
import { useSession } from "@/shared/state/session";
import { supportEmailComposeUrl } from "@/shared/lib/support-links";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { useCategories } from "@/shared/hooks/use-categories";
import { CategoryIcon } from "@/shared/components/category-icon";
import { Skeleton } from "@/shared/ui/skeleton";

const adminNavigation = [
  { href: "/admin/providers", label: "Duyệt hồ sơ", Icon: UserRound },
  { href: "/admin/categories", label: "Danh mục", Icon: LayoutGrid },
  { href: "/admin/bookings", label: "Lịch hẹn", Icon: CalendarCheck },
  { href: "/admin/packages", label: "Duyệt gói", Icon: PackageCheck },
  { href: "/admin/reviews", label: "Đánh giá", Icon: Star },
  { href: "/admin/accounts", label: "Tài khoản", Icon: Users },
  { href: "/admin/backups", label: "Sao lưu", Icon: Database },
];

export function SiteHeader() {
  const router = useRouter();
  const { account, customerProfile, providerProfile, signOut } = useSession();
  const { categories, loading: categoriesLoading, error: categoriesError } = useCategories();
  const [menuOpen, setMenuOpen] = useState(false);
  const [accountOpen, setAccountOpen] = useState(false);
  const [logoutOpen, setLogoutOpen] = useState(false);
  const [signingOut, setSigningOut] = useState(false);

  async function handleSignOut() {
    setSigningOut(true);
    await signOut();
    setSigningOut(false);
    setLogoutOpen(false);
    setAccountOpen(false);
    router.push("/");
  }

  const navLinks = account?.role === "PROVIDER"
    ? [
        { href: "/history", label: "Lịch hẹn" },
        { href: "/provider-dashboard/packages", label: "Gói dịch vụ" },
        { href: "/provider-dashboard/profile", label: "Hồ sơ" },
      ]
    : account?.role === "ADMIN"
      ? adminNavigation
      : [
          { href: "/#services", label: "Dịch vụ" },
          { href: "/history", label: "Lịch hẹn" },
          { href: "/account", label: "Hồ sơ cá nhân" },
          { href: "/notifications", label: "Thông báo" },
        ];

  const avatarUrl = account?.role === "CUSTOMER"
    ? customerProfile?.avatarUrl
    : account?.role === "PROVIDER"
      ? providerProfile?.imageUrl
      : null;

  return (
    <header className="sticky top-0 z-40 border-b border-border bg-surface shadow-sm">
      <nav aria-label="Điều hướng chính" className="mx-auto grid min-h-[64px] max-w-[1600px] grid-cols-[minmax(0,1fr)_auto] items-center gap-x-3 px-4 py-2 sm:px-6 md:h-[72px] md:min-h-0 md:grid-cols-[170px_minmax(0,1fr)] md:gap-6 md:py-0">
        <Link href="/" className="flex min-h-11 min-w-0 items-center gap-2 text-lg font-bold tracking-tight text-brand-700 sm:text-xl" aria-label="Nhà Tốt - Trang chủ">
          <span className="grid h-9 w-9 shrink-0 place-items-center rounded-md bg-brand-600 text-lg text-white">n</span>
          nhà tốt
        </Link>

        <div className="col-start-2 row-start-1 flex items-center justify-end gap-1.5 sm:gap-2 md:col-start-2">
          {account && (
            <Link href="/history" className="hidden min-h-11 items-center gap-2 rounded-md px-2 text-sm font-semibold text-muted transition-colors hover:bg-brand-50 xl:flex">
              <CalendarCheck className="h-5 w-5" /> Đơn đặt lịch
            </Link>
          )}
          <a href={supportEmailComposeUrl} target="_blank" rel="noopener noreferrer" className="hidden min-h-11 items-center gap-2 rounded-md px-2 text-sm font-semibold text-muted transition-colors hover:bg-brand-50 xl:flex">
            <Headphones className="h-5 w-5" /> Hỗ trợ
          </a>
          {account ? (
            <>
              <Link href="/notifications" aria-label="Thông báo" className="grid h-11 w-11 place-items-center rounded-md text-muted hover:bg-brand-50">
                <Bell className="h-5 w-5" />
              </Link>
              <button
                type="button"
                aria-label={`Tài khoản: ${account.fullName}`}
                aria-expanded={accountOpen}
                aria-controls={accountOpen ? "account-menu" : undefined}
                onClick={() => setAccountOpen((current) => !current)}
                className="flex min-h-11 items-center gap-1.5 rounded-md border border-border bg-surface px-1.5 text-sm font-semibold transition-colors hover:bg-bg sm:gap-2 sm:px-2"
              >
                {avatarUrl ? (
                  <img src={avatarUrl} alt="" className="h-8 w-8 rounded-full object-cover" />
                ) : (
                  <span className="grid h-8 w-8 place-items-center rounded-full bg-brand-100 text-brand-700">
                    <UserRound className="h-4 w-4" />
                  </span>
                )}
                <span className="hidden max-w-32 truncate lg:block">{account.fullName}</span>
                <ChevronDown className="h-4 w-4" />
              </button>
            </>
          ) : (
            <div className="hidden items-center gap-2 sm:flex">
              <Link href="/register?role=PROVIDER" prefetch={false} className="text-sm font-semibold text-muted transition-colors hover:text-brand-700">Đăng ký đối tác</Link>
              <Link href="/login" className="inline-flex min-h-11 items-center rounded-md bg-brand-600 px-4 text-sm font-semibold text-white transition-colors hover:bg-brand-700">Đăng nhập</Link>
            </div>
          )}
          <button type="button" aria-label={menuOpen ? "Đóng menu" : "Mở menu"} aria-expanded={menuOpen} aria-controls={menuOpen ? "mobile-navigation" : undefined} onClick={() => setMenuOpen((current) => !current)} className="grid h-11 w-11 shrink-0 place-items-center rounded-md transition-colors hover:bg-brand-50 md:hidden">
            {menuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>
      </nav>
      {account?.role !== "ADMIN" && (
        <div className="hidden border-t border-border/70 bg-surface md:block">
          <nav aria-label="Danh mục dịch vụ" className="mx-auto flex h-11 max-w-[1600px] items-center gap-1 overflow-x-auto px-4 sm:px-6">
              {categoriesLoading ? (
                <div className="flex items-center gap-2 px-3" role="status" aria-label="Đang tải danh mục">
                  <Skeleton className="h-5 w-28" /><Skeleton className="h-5 w-28" />
                </div>
              ) : categoriesError ? (
                <p role="alert" className="px-3 text-sm text-danger">Không tải được danh mục dịch vụ.</p>
              ) : categories.map((category, index) => (
                <div key={category.id} className="flex shrink-0 items-center gap-2">
                  {index > 0 && <span aria-hidden="true" className="text-muted">/</span>}
                  <Link href={`/services/${encodeURIComponent(category.id)}`} className="flex min-h-10 items-center gap-2 rounded-md px-3 text-sm font-semibold text-text transition-colors hover:bg-brand-50">
                    <CategoryIcon icon={category.icon} className="h-4 w-4 text-brand-600" aria-hidden="true" />
                    {category.name}
                  </Link>
                </div>
              ))}
              {account?.role === "PROVIDER" && (
                <Link href="/provider-dashboard/packages" className="ml-auto flex min-h-10 shrink-0 items-center rounded-md px-3 text-sm font-semibold text-brand-700 transition-colors hover:bg-brand-50">Quản lý gói dịch vụ</Link>
              )}
          </nav>
        </div>
      )}

      {menuOpen && (
        <div id="mobile-navigation" className="border-t border-border bg-surface px-4 py-3 md:hidden">
          <nav aria-label="Điều hướng trên thiết bị di động" className="mx-auto flex max-w-7xl flex-col">
            {account
              ? navLinks.map((link) => <Link key={link.href} href={link.href} onClick={() => setMenuOpen(false)} className="flex min-h-11 items-center rounded-md px-3 text-sm font-semibold transition-colors hover:bg-brand-50">{link.label}</Link>)
              : (
                  <>
                    <Link href="/#services" onClick={() => setMenuOpen(false)} className="flex min-h-11 items-center rounded-md px-3 text-sm font-semibold transition-colors hover:bg-brand-50">Dịch vụ</Link>
                    {categories.map((category) => (
                      <Link key={category.id} href={`/services/${encodeURIComponent(category.id)}`} onClick={() => setMenuOpen(false)} className="flex min-h-11 items-center rounded-md px-3 text-sm font-semibold transition-colors hover:bg-brand-50">
                        {category.name}
                      </Link>
                    ))}
                    <Link href="/register?role=PROVIDER" prefetch={false} onClick={() => setMenuOpen(false)} className="mt-2 flex min-h-11 items-center justify-center rounded-md border border-border px-4 text-sm font-semibold text-brand-700">Đăng ký đối tác</Link>
                    <Link href="/login" onClick={() => setMenuOpen(false)} className="mt-2 flex min-h-11 items-center justify-center rounded-md bg-brand-600 px-4 text-sm font-semibold text-white transition-colors hover:bg-brand-700">Đăng nhập</Link>
                  </>
                )}
          </nav>
        </div>
      )}

      {account && accountOpen && (
        <div id="account-menu" className="absolute right-4 top-14 w-[min(18rem,calc(100vw-2rem))] rounded-lg border border-border bg-surface p-3 shadow-md md:right-6">
          <p className="px-2 py-1 text-sm font-bold">{account.fullName}</p>
          <p className="px-2 pb-3 text-xs text-muted">{account.email}</p>
          <Link href="/history" onClick={() => setAccountOpen(false)} className="flex min-h-11 items-center rounded-md px-3 text-sm transition-colors hover:bg-brand-50">Lịch hẹn</Link>
          {account.role === "CUSTOMER" && <Link href="/account" onClick={() => setAccountOpen(false)} className="flex min-h-11 items-center rounded-md px-3 text-sm transition-colors hover:bg-brand-50">Hồ sơ cá nhân</Link>}
          {account.role === "PROVIDER" && <Link href="/provider-dashboard/profile" onClick={() => setAccountOpen(false)} className="flex min-h-11 items-center rounded-md px-3 text-sm transition-colors hover:bg-brand-50">Hồ sơ nhà cung cấp</Link>}
          <button type="button" onClick={() => setLogoutOpen(true)} className="flex min-h-11 w-full items-center gap-2 rounded-md px-3 text-sm font-semibold text-danger hover:bg-danger-bg">
            <LogOut className="h-4 w-4" /> Đăng xuất
          </button>
        </div>
      )}

      <ConfirmDialog
        open={logoutOpen}
        title="Đăng xuất khỏi Nhà Tốt?"
        description="Phiên đăng nhập hiện tại sẽ kết thúc trên thiết bị này."
        confirmLabel="Đăng xuất"
        loading={signingOut}
        onCancel={() => setLogoutOpen(false)}
        onConfirm={() => void handleSignOut()}
      />
    </header>
  );
}
