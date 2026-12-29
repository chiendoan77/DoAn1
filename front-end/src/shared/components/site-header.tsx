"use client";

import { SafeImage } from "@/shared/ui/safe-image";
import { Brand } from "./brand";
import Link from "next/link";
import {
  Bell,
  CalendarCheck,
  ChevronDown,
  Database,
  Headphones,
  LayoutDashboard,
  LayoutGrid,
  LogOut,
  Menu,
  PackageCheck,
  Star,
  UserRound,
  Users,
  X,
} from "lucide-react";
import { homeForRole } from "@/shared/lib/dashboard-links";
import { supportEmailComposeUrl } from "@/shared/lib/support-links";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { CategoryIcon } from "@/shared/components/category-icon";
import { Skeleton } from "@/shared/ui/skeleton";
import { useSiteHeaderViewModel } from "../view-model/use-site-header";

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
  const {
    account,
    categories,
    categoriesLoading,
    categoriesError,
    menuOpen,
    setMenuOpen,
    accountOpen,
    setAccountOpen,
    logoutOpen,
    setLogoutOpen,
    signingOut,
    handleSignOut,
    avatarUrl,
  } = useSiteHeaderViewModel();

  const isAdmin = account?.role === "ADMIN";
  const navLinks =
    account?.role === "PROVIDER"
      ? [
          { href: "/history", label: "Lịch hẹn" },
          { href: "/provider-dashboard/packages", label: "Gói dịch vụ" },
          { href: "/provider-dashboard/profile", label: "Hồ sơ" },
        ]
      : isAdmin
        ? adminNavigation
        : [
            { href: "/#services", label: "Dịch vụ" },
            { href: "/history", label: "Lịch hẹn" },
            { href: "/account", label: "Hồ sơ cá nhân" },
            { href: "/notifications", label: "Thông báo" },
          ];

  return (
    <header className="site-header">
      <div className="nav-bar">
        <Brand />
        {!isAdmin && (
          <div className="category-strip">
            <nav
              aria-label="Danh mục dịch vụ"
              className="flex items-center gap-1 overflow-x-auto"
            >
              {categoriesLoading ? (
                <div
                  className="flex items-center gap-2 px-3"
                  role="status"
                  aria-label="Đang tải danh mục"
                >
                  <Skeleton className="h-5 w-28" />
                  <Skeleton className="h-5 w-28" />
                </div>
              ) : categoriesError ? (
                <p role="alert" className="px-3 text-sm text-danger">
                  Không tải được danh mục dịch vụ.
                </p>
              ) : (
                categories.map((category, index) => (
                  <div
                    key={category.id}
                    className="flex shrink-0 items-center gap-2"
                  >
                    {index > 0 && (
                      <span aria-hidden="true" className="sr-only">
                        /
                      </span>
                    )}
                    <Link
                      href={`/services/${encodeURIComponent(category.id)}`}
                      className="flex min-h-10 items-center gap-2 rounded-md px-3 text-sm font-semibold text-text transition-colors hover:bg-brand-50"
                    >
                      <CategoryIcon
                        icon={category.icon}
                        className="h-4 w-4"
                        aria-hidden="true"
                      />
                      {category.name}
                    </Link>
                  </div>
                ))
              )}
              {account?.role === "PROVIDER" && (
                <Link
                  href="/provider-dashboard/packages"
                  className="ml-auto flex min-h-10 shrink-0 items-center rounded-md px-3 text-sm font-semibold text-brand-700 transition-colors hover:bg-brand-50"
                >
                  Quản lý gói dịch vụ
                </Link>
              )}
            </nav>
          </div>
        )}
        <nav
          aria-label="Điều hướng chính"
          className="ml-auto flex shrink-0 items-center gap-2"
        >
          {account && !isAdmin && (
            <Link
              href="/history"
              className="hidden min-h-11 items-center gap-2 rounded-md px-2 text-sm font-semibold text-text transition-colors hover:bg-brand-50 xl:flex"
            >
              <CalendarCheck className="h-5 w-5" /> Đơn đặt lịch
            </Link>
          )}
          {!isAdmin && (
            <a
              href={supportEmailComposeUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="hidden min-h-11 items-center gap-2 rounded-md px-2 text-sm font-semibold text-text transition-colors hover:bg-brand-50 xl:flex"
            >
              <Headphones className="h-5 w-5" /> Hỗ trợ
            </a>
          )}
          {account ? (
            <>
              <Link
                href="/notifications"
                aria-label="Thông báo"
                className="grid h-11 w-11 place-items-center rounded-md text-muted hover:bg-brand-50"
              >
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
                  <SafeImage
                    src={avatarUrl}
                    alt=""
                    className="avatar h-8 w-8"
                    placeholderIcon={
                      <UserRound className="size-4 text-muted" aria-hidden />
                    }
                  />
                ) : (
                  <span className="avatar grid h-8 w-8 place-items-center bg-surface-muted text-muted">
                    <UserRound className="h-4 w-4" />
                  </span>
                )}
                <span className="hidden max-w-32 truncate lg:block">
                  {account.fullName}
                </span>
                <ChevronDown className="h-4 w-4" />
              </button>
            </>
          ) : (
            <div className="flex items-center gap-5">
              <Link
                href="/register?role=PROVIDER"
                prefetch={false}
                className="hidden lg:inline text-sm font-semibold text-text transition-colors hover:text-brand-700"
              >
                Đăng ký đối tác
              </Link>
              <Link href="/login" className="action primary">
                Đăng nhập
              </Link>
            </div>
          )}
          <button
            type="button"
            aria-label={menuOpen ? "Đóng menu" : "Mở menu"}
            aria-expanded={menuOpen}
            aria-controls={menuOpen ? "mobile-navigation" : undefined}
            onClick={() => setMenuOpen((current) => !current)}
            className="open-mobile-menu grid h-11 w-11 shrink-0 place-items-center rounded-md transition-colors hover:bg-brand-50 lg:hidden"
          >
            {menuOpen ? (
              <X className="h-5 w-5" />
            ) : (
              <Menu className="h-5 w-5" />
            )}
          </button>
        </nav>
      </div>
      {menuOpen && (
        <div id="mobile-navigation" className="mobile-drawer lg:hidden">
          <button
            type="button"
            onClick={() => setMenuOpen(false)}
            className="absolute right-4 top-5"
            aria-label="Đóng điều hướng"
          >
            <X />
          </button>
          <nav
            aria-label="Điều hướng trên thiết bị di động"
            className="mt-12 flex flex-col"
          >
            {account ? (
              navLinks.map((link) => (
                <Link
                  key={link.href}
                  href={link.href}
                  onClick={() => setMenuOpen(false)}
                  className="flex min-h-11 items-center rounded-md px-3 text-sm font-semibold transition-colors hover:bg-brand-50"
                >
                  {link.label}
                </Link>
              ))
            ) : (
              <>
                <Link
                  href="/#services"
                  onClick={() => setMenuOpen(false)}
                  className="flex min-h-11 items-center rounded-md px-3 text-sm font-semibold transition-colors hover:bg-brand-50"
                >
                  Dịch vụ
                </Link>
                {categories.map((category) => (
                  <Link
                    key={category.id}
                    href={`/services/${encodeURIComponent(category.id)}`}
                    onClick={() => setMenuOpen(false)}
                    className="flex min-h-11 items-center rounded-md px-3 text-sm font-semibold transition-colors hover:bg-brand-50"
                  >
                    {category.name}
                  </Link>
                ))}
                <Link
                  href="/register?role=PROVIDER"
                  prefetch={false}
                  onClick={() => setMenuOpen(false)}
                  className="action secondary mt-2"
                >
                  Đăng ký đối tác
                </Link>
                <Link
                  href="/login"
                  onClick={() => setMenuOpen(false)}
                  className="action primary mt-2"
                >
                  Đăng nhập
                </Link>
              </>
            )}
          </nav>
        </div>
      )}

      {account && accountOpen && (
        <div
          id="account-menu"
          className="absolute right-0 top-full mt-2 w-[min(18rem,calc(100vw-2rem))] rounded-lg border border-border bg-surface p-3 shadow-md md:right-6"
        >
          <p className="px-2 py-1 text-sm font-bold">{account.fullName}</p>
          <p className="px-2 pb-3 text-xs text-muted">{account.email}</p>
          {isAdmin ? (
            <Link
              href={homeForRole(account.role)}
              onClick={() => setAccountOpen(false)}
              className="mb-1 flex min-h-11 items-center gap-2 rounded-md bg-brand-50 px-3 text-sm font-semibold text-brand-700 transition-colors hover:bg-brand-100"
            >
              <LayoutDashboard className="h-4 w-4" aria-hidden="true" />
              Trang quản trị
            </Link>
          ) : (
            <Link
              href="/history"
              onClick={() => setAccountOpen(false)}
              className="flex min-h-11 items-center rounded-md px-3 text-sm transition-colors hover:bg-brand-50"
            >
              Lịch hẹn
            </Link>
          )}
          {account.role === "CUSTOMER" && (
            <Link
              href="/account"
              onClick={() => setAccountOpen(false)}
              className="flex min-h-11 items-center rounded-md px-3 text-sm transition-colors hover:bg-brand-50"
            >
              Hồ sơ cá nhân
            </Link>
          )}
          {account.role === "PROVIDER" && (
            <Link
              href="/provider-dashboard/profile"
              onClick={() => setAccountOpen(false)}
              className="flex min-h-11 items-center rounded-md px-3 text-sm transition-colors hover:bg-brand-50"
            >
              Hồ sơ nhà cung cấp
            </Link>
          )}
          <button
            type="button"
            onClick={() => setLogoutOpen(true)}
            className="flex min-h-11 w-full items-center gap-2 rounded-md px-3 text-sm font-semibold text-danger hover:bg-danger-bg"
          >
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
