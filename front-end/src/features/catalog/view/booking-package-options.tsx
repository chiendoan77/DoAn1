import { Check, Clock3 } from "lucide-react";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";

type Props = {
  selectedPackage: ServicePackage | null;
  visiblePackages: ServicePackage[];
  packagesLoading: boolean;
  packagesError: string;
  onChoosePackage: (item: ServicePackage) => void;
};

export function BookingPackageOptions({
  selectedPackage,
  visiblePackages,
  packagesLoading,
  packagesError,
  onChoosePackage,
}: Props) {
  return (
    <section aria-labelledby="booking-packages-title" className="grid gap-2">
      <h3 id="booking-packages-title" className="font-bold text-text">
        Chọn gói dịch vụ
      </h3>
      {packagesError ? (
        <p
          role="alert"
          className="rounded-md border border-danger/20 bg-danger-bg p-4 text-sm text-danger"
        >
          {packagesError}
        </p>
      ) : packagesLoading ? (
        <div
          className="grid grid-cols-1 items-stretch gap-4 sm:grid-cols-2"
          role="status"
          aria-label="Đang tải gói dịch vụ"
        >
          {[1, 2].map((item) => (
            <Skeleton key={item} className="h-64" />
          ))}
        </div>
      ) : visiblePackages.length === 0 ? (
        <EmptyState
          title="Nhà cung cấp chưa có gói được duyệt"
          description="Hãy chọn nhà cung cấp khác hoặc quay lại sau."
        />
      ) : (
        <div className="grid gap-2">
          {visiblePackages.map((item) => {
            const isPackageSelected = selectedPackage?.id === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onChoosePackage(item)}
                aria-pressed={isPackageSelected}
                aria-label={`${isPackageSelected ? "Đã chọn gói này" : "Chọn gói này"}: ${item.name}`}
                className="package-option"
              >
                <span className="flex justify-between gap-3 font-bold">
                  {item.name}
                  <span className="shrink-0 text-text">
                    {new Intl.NumberFormat("vi-VN").format(item.price)} ₫
                  </span>
                </span>
                <span className="mt-2 flex items-center gap-1 text-xs text-muted">
                  <Clock3 size={15} /> {item.durationMinutes} phút
                  {isPackageSelected && (
                    <Check
                      className="ml-auto text-brand-600"
                      size={18}
                      aria-hidden
                    />
                  )}
                </span>
                <span className="mt-1 line-clamp-2 text-sm text-muted">
                  {item.description}
                </span>
              </button>
            );
          })}
        </div>
      )}
    </section>
  );
}
