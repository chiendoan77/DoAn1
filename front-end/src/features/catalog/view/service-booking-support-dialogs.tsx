"use client";

import { formatBookingTime } from "@/shared/lib/booking-time";
import Link from "next/link";
import type { Provider, ServicePackage } from "@/lib/api";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Dialog } from "@/shared/ui/dialog";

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

type AuthPromptProps = {
  open: boolean;
  servicePath: string;
  onClose: () => void;
};

export function ServiceBookingAuthPrompt({
  open,
  servicePath,
  onClose,
}: AuthPromptProps) {
  return (
    <Dialog
      open={open}
      id="booking-auth-dialog"
      title="Đăng nhập để đặt lịch"
      description="Bạn cần đăng nhập hoặc tạo tài khoản khách hàng trước khi đặt lịch."
      onClose={onClose}
    >
      <div className="grid gap-4">
        <div className="grid gap-3 sm:grid-cols-2">
          <Link
            href={`/login?next=${encodeURIComponent(servicePath)}`}
            onNavigate={onClose}
            className="action primary"
          >
            Đăng nhập
          </Link>
          <Link
            href={`/register?role=CUSTOMER&next=${encodeURIComponent(servicePath)}`}
            onNavigate={onClose}
            className="action secondary"
          >
            Đăng ký khách hàng
          </Link>
        </div>
        <button
          type="button"
          onClick={onClose}
          className="action cancel"
        >
          Để sau
        </button>
      </div>
    </Dialog>
  );
}
