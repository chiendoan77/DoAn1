"use client";

import { BookingClock } from "./booking-clock";
import { Button } from "@/shared/ui/button";
import { Textarea } from "@/shared/ui/textarea";
import { useEffect, useRef, type FormEvent, type RefObject } from "react";
import { CalendarDays, MapPin, Sparkles, X } from "lucide-react";
import type { Provider } from "@/shared/model/profile-types";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { BookingPackageOptions } from "./booking-package-options";
import { SafeImage } from "@/shared/ui/safe-image";

type Props = {
  provider: Provider | null;
  selectedPackage: ServicePackage | null;
  visiblePackages: ServicePackage[];
  packagesLoading: boolean;
  packagesError: string;
  scheduledAt: string;
  minimumScheduledAt: string | undefined;
  bookingComplete: boolean;
  address: string;
  description: string;
  bookingError: string;
  bookingSubmitting: boolean;
  bookingDialogRef: RefObject<HTMLElement | null>;
  closeButtonRef: RefObject<HTMLButtonElement | null>;
  onCloseBooking: () => void;
  onPrepareBooking: (event: FormEvent<HTMLFormElement>) => void;
  onChoosePackage: (item: ServicePackage) => void;
  onScheduledAtChange: (value: string) => void;
  onAddressChange: (value: string) => void;
  onDescriptionChange: (value: string) => void;
};

export function ServiceBookingDialog({
  provider,
  selectedPackage,
  visiblePackages,
  packagesLoading,
  packagesError,
  scheduledAt,
  minimumScheduledAt,
  bookingComplete,
  address,
  description,
  bookingError,
  bookingSubmitting,
  bookingDialogRef,
  closeButtonRef,
  onCloseBooking,
  onPrepareBooking,
  onChoosePackage,
  onScheduledAtChange,
  onAddressChange,
  onDescriptionChange,
}: Props) {
  const errorRef = useRef<HTMLParagraphElement>(null);
  useEffect(() => {
    if (bookingError) errorRef.current?.focus();
  }, [bookingError]);

  if (!provider) return null;
  return (
    <div
      className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onCloseBooking();
      }}
    >
      <section
        ref={bookingDialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="booking-dialog-title"
        tabIndex={-1}
        lang="vi-VN"
        className="booking-drawer ml-auto grid h-dvh w-full max-w-xl grid-rows-[auto_minmax(0,1fr)] overflow-hidden bg-surface shadow-lg"
      >
        <aside className="flex max-h-[28dvh] items-center gap-4 overflow-y-auto bg-brand-50 p-4">
          <SafeImage
            src={provider.imageUrl}
            alt={provider.fullName}
            className="avatar h-20 w-20 shrink-0"
          />
          <div className="grid min-w-0 gap-1">
            <p className="text-sm font-semibold text-brand-700">Nhà cung cấp</p>
            <h3 className="truncate text-lg font-bold text-text">
              {provider.fullName}
            </h3>
            <p className="truncate text-sm text-muted">
              {selectedPackage?.name ?? "Chưa chọn gói dịch vụ"}
            </p>
            {selectedPackage && (
              <p className="whitespace-nowrap text-base font-bold text-brand-700">
                {new Intl.NumberFormat("vi-VN").format(selectedPackage.price)} ₫
              </p>
            )}
          </div>
        </aside>
        <div className="min-h-0 overflow-y-auto overscroll-y-contain [scrollbar-gutter:stable]">
          <header className="sticky top-0 z-10 flex items-start justify-between bg-surface border-b border-border px-4 py-3">
            <div>
              <p className="text-sm font-bold text-brand-600">Gửi yêu cầu</p>
              <h2
                id="booking-dialog-title"
                className="mt-1 text-xl font-bold text-text"
              >
                Đặt lịch dịch vụ
              </h2>
            </div>
            <button
              ref={closeButtonRef}
              type="button"
              onClick={onCloseBooking}
              aria-label="Đóng cửa sổ đặt lịch"
              className="action cancel w-10"
            >
              <X className="h-5 w-5" />
            </button>
          </header>
          <form
            onSubmit={onPrepareBooking}
            className="grid grid-cols-1 gap-6 p-4 sm:p-6"
          >
            <BookingPackageOptions
              selectedPackage={selectedPackage}
              visiblePackages={visiblePackages}
              packagesLoading={packagesLoading}
              packagesError={packagesError}
              onChoosePackage={onChoosePackage}
            />
            <FormField htmlFor="scheduledAt" label="Thời gian hẹn">
              <Input
                id="scheduledAt"
                required
                lang="vi-VN"
                type="datetime-local"
                min={minimumScheduledAt}
                value={scheduledAt}
                icon={<CalendarDays />}
                onChange={(event) => onScheduledAtChange(event.target.value)}
              />
            </FormField>
            <BookingClock value={scheduledAt} onChange={onScheduledAtChange} />
            <FormField htmlFor="bookingAddress" label="Địa chỉ thực hiện">
              <Input
                id="bookingAddress"
                required
                maxLength={500}
                value={address}
                icon={<MapPin />}
                onChange={(event) => onAddressChange(event.target.value)}
              />
            </FormField>
            <FormField htmlFor="bookingDescription" label="Mô tả công việc">
              <div className="group relative">
                <Sparkles
                  aria-hidden="true"
                  className="pointer-events-none absolute left-3.5 top-3.5 h-5 w-5 text-muted transition-colors group-focus-within:text-brand-600"
                />
                <Textarea
                  id="bookingDescription"
                  required
                  maxLength={1000}
                  rows={3}
                  value={description}
                  onChange={(event) => onDescriptionChange(event.target.value)}
                  className="w-full resize-y rounded-md border border-border bg-surface py-3 pl-11 pr-3.5 text-base text-text outline-none transition focus:border-brand-500 focus:ring-2 focus:ring-brand-500/20"
                />
              </div>
            </FormField>
            {bookingError && (
              <p
                ref={errorRef}
                tabIndex={-1}
                role="alert"
                className="rounded-md bg-danger-bg p-3 text-sm text-danger"
              >
                {bookingError}
              </p>
            )}
            <div>
              <Button
                loading={bookingSubmitting}
                size="lg"
                type="submit"
                disabled={bookingSubmitting || !bookingComplete}
                className="w-full"
              >
                Tiếp tục
              </Button>
              {!bookingComplete && (
                <p className="mt-2 text-sm text-muted">
                  Chọn gói, nhập thời gian, địa chỉ và mô tả công việc để tiếp
                  tục.
                </p>
              )}
              <button
                type="button"
                onClick={onCloseBooking}
                className="action cancel mt-2 w-full"
              >
                Hủy
              </button>
            </div>
          </form>
        </div>
      </section>
    </div>
  );
}
