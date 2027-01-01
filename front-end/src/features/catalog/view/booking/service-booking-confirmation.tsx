"use client";

import { formatBookingTime } from "@/shared/utils/booking-time";
import type { Provider } from "@/shared/model/profile-types";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";

type ConfirmationProps = {
  provider: Provider | null;
  selectedPackage: ServicePackage | null;
  scheduledAt: string;
  address: string;
  open: boolean;
  loading: boolean;
  onCancel: () => void;
  onConfirm: () => void;
};

export function ServiceBookingConfirmation({
  provider,
  selectedPackage,
  scheduledAt,
  address,
  open,
  loading,
  onCancel,
  onConfirm,
}: ConfirmationProps) {
  if (!provider || !selectedPackage) return null;

  return (
    <ConfirmDialog
      open={open}
      title="Gửi yêu cầu đặt lịch?"
      description="Kiểm tra lại gói, thời gian, địa chỉ và mô tả công việc."
      confirmLabel="Gửi yêu cầu"
      loading={loading}
      onCancel={onCancel}
      onConfirm={onConfirm}
    >
      <dl className="grid gap-3 rounded-md border border-border bg-bg p-4 text-sm">
        <div>
          <dt className="text-muted">Gói</dt>
          <dd className="mt-1 font-bold">{selectedPackage.name}</dd>
        </div>
        <div>
          <dt className="text-muted">Thời gian</dt>
          <dd className="mt-1">
            {scheduledAt ? formatBookingTime(scheduledAt) : ""}
          </dd>
        </div>
        <div>
          <dt className="text-muted">Địa chỉ</dt>
          <dd className="mt-1">{address}</dd>
        </div>
      </dl>
    </ConfirmDialog>
  );
}
