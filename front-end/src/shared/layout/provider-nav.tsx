import Link from "next/link";
import { CalendarCheck, Package, UserRound } from "lucide-react";

export function ProviderNav({ current }: { current: "profile" | "packages" }) {
  return (
    <nav aria-label="Quản lý dịch vụ" className="provider-nav">
      <Link
        href="/provider-dashboard/profile"
        aria-current={current === "profile" ? "page" : undefined}
      >
        <UserRound /> Hồ sơ
      </Link>
      <Link
        href="/provider-dashboard/packages"
        aria-current={current === "packages" ? "page" : undefined}
      >
        <Package /> Gói dịch vụ
      </Link>
      <Link href="/history">
        <CalendarCheck /> Lịch hẹn
      </Link>
    </nav>
  );
}
