"use client";

import type { FormEvent, RefObject } from "react";
import { CalendarDays, Check, Clock3, MapPin, Sparkles, X } from "lucide-react";
import type { Provider, ServicePackage } from "@/lib/api";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import { SafeImage } from "@/shared/ui/safe-image";
import {
  ServiceBookingAuthPrompt,
  ServiceBookingConfirmation,
} from "./service-booking-support-dialogs";

type Props = {
  provider: Provider | null;
  selectedPackage: ServicePackage | null;
  visiblePackages: ServicePackage[];
  packagesLoading: boolean;
  packagesError: string;
  scheduledAt: string;
  address: string;
  description: string;
  confirmOpen: boolean;
  authPromptOpen: boolean;
  bookingError: string;
  bookingSubmitting: boolean;
  servicePath: string;
  bookingDialogRef: RefObject<HTMLElement | null>;
  closeButtonRef: RefObject<HTMLButtonElement | null>;
  onCloseBooking: () => void;
  onPrepareBooking: (event: FormEvent<HTMLFormElement>) => void;
  onChoosePackage: (item: ServicePackage) => void;
  onScheduledAtChange: (value: string) => void;
  onAddressChange: (value: string) => void;
  onDescriptionChange: (value: string) => void;
  onConfirmBooking: () => void;
  onConfirmOpenChange: (open: boolean) => void;
  onAuthPromptOpenChange: (open: boolean) => void;
};

function minimumDateTime() {
  const date = new Date(Date.now() + 60 * 60 * 1000);
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset());
  return date.toISOString().slice(0, 16);
}

export function ServiceBookingDialogs({
  provider,
  selectedPackage,
  visiblePackages,
  packagesLoading,
  packagesError,
  scheduledAt,
  address,
  description,
  confirmOpen,
  authPromptOpen,
  bookingError,
  bookingSubmitting,
  servicePath,
  bookingDialogRef,
  closeButtonRef,
  onCloseBooking,
  onPrepareBooking,
  onChoosePackage,
  onScheduledAtChange,
  onAddressChange,
  onDescriptionChange,
  onConfirmBooking,
  onConfirmOpenChange,
  onAuthPromptOpenChange,
}: Props) {
  return (
    <>
      {provider && (
        <div
          className="fixed inset-0 z-50 overflow-y-auto bg-text/70 p-2 backdrop-blur-sm sm:p-4"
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
            className="mx-auto my-1 grid h-[calc(100dvh-1rem)] max-h-[calc(100dvh-1rem)] w-full max-w-4xl grid-rows-[auto_minmax(0,1fr)] overflow-hidden rounded-xl border-2 border-border-strong bg-surface shadow-lg sm:my-2 sm:h-[calc(100dvh-2rem)] sm:max-h-[calc(100dvh-2rem)] lg:my-auto lg:grid-cols-[minmax(14rem,0.65fr)_minmax(0,1.35fr)] lg:grid-rows-1"
          >
            <aside className="flex min-h-0 flex-col overflow-y-auto overscroll-y-contain bg-brand-50 [scrollbar-gutter:stable]">
              <SafeImage
                src={provider.imageUrl}
                alt={provider.fullName}
                className="aspect-[16/7] max-h-56 w-full"
              />
              <div className="grid gap-1.5 p-4">
                <p className="text-sm font-semibold text-brand-700">Nhà cung cấp</p>
                <h3 className="text-lg font-bold text-text">{provider.fullName}</h3>
                <p className="text-sm text-muted">
                  {selectedPackage?.name ?? "Chưa chọn gói dịch vụ"}
                </p>
                {selectedPackage && (
                  <p className="whitespace-nowrap text-xl font-bold text-brand-700">
                    {new Intl.NumberFormat("vi-VN").format(selectedPackage.price)} ₫
                  </p>
                )}
              </div>
            </aside>
            <div className="min-h-0 overflow-y-auto overscroll-y-contain [scrollbar-gutter:stable]">
              <header className="flex items-start justify-between border-b border-border px-4 py-3">
                <div>
                  <p className="text-sm font-bold text-brand-600">Gửi yêu cầu</p>
                  <h2 id="booking-dialog-title" className="mt-1 text-xl font-bold text-text">
                    Đặt lịch dịch vụ
                  </h2>
                </div>
                <button
                  ref={closeButtonRef}
                  type="button"
                  onClick={onCloseBooking}
                  aria-label="Đóng cửa sổ đặt lịch"
                  className="grid h-10 w-10 place-items-center rounded-md text-muted hover:bg-brand-50 hover:text-brand-700"
                >
                  <X className="h-5 w-5" />
                </button>
              </header>
              <form onSubmit={onPrepareBooking} className="grid gap-3 p-4">
                <section aria-labelledby="booking-packages-title" className="grid gap-2">
                  <h3 id="booking-packages-title" className="font-bold text-text">
                    Chọn gói dịch vụ
                  </h3>
                  {packagesError ? (
                    <p role="alert" className="rounded-md border border-danger/20 bg-danger-bg p-4 text-sm text-danger">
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
                            className={`flex min-h-14 w-full items-center gap-3 rounded-md border px-3 py-2 text-left transition-colors ${isPackageSelected ? "border-brand-600 bg-brand-50" : "border-border bg-surface hover:border-brand-500"}`}
                          >
                            <span
                              className={`grid h-6 w-6 shrink-0 place-items-center rounded-full border ${isPackageSelected ? "border-brand-600 bg-brand-600 text-white" : "border-border bg-surface text-transparent"}`}
                            >
                              <Check className="h-4 w-4" aria-hidden="true" />
                            </span>
                            <span className="min-w-0 flex-1">
                              <span className="block truncate text-sm font-bold text-text">
                                {item.name}
                              </span>
                              <span className="mt-0.5 block truncate text-xs text-muted">
                                {item.description}
                              </span>
                            </span>
                            <span className="shrink-0 text-right">
                              <span className="block whitespace-nowrap text-sm font-bold text-brand-700">
                                {new Intl.NumberFormat("vi-VN").format(item.price)} ₫
                              </span>
                              <span className="mt-0.5 flex items-center justify-end gap-1 text-xs text-muted">
                                <Clock3 className="h-3.5 w-3.5" /> {item.durationMinutes} phút
                              </span>
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  )}
                </section>
                <FormField htmlFor="scheduledAt" label="Thời gian hẹn">
                  <Input
                    id="scheduledAt"
                    required
                    lang="vi-VN"
                    type="datetime-local"
                    min={minimumDateTime()}
                    value={scheduledAt}
                    icon={<CalendarDays />}
                    onChange={(event) => onScheduledAtChange(event.target.value)}
                  />
                </FormField>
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
                    <textarea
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
                  <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm text-danger">
                    {bookingError}
                  </p>
                )}
                <div>
                  <button
                    type="submit"
                    disabled={
                      bookingSubmitting ||
                      !selectedPackage ||
                      !scheduledAt ||
                      !address.trim() ||
                      !description.trim()
                    }
                    className="h-12 w-full rounded-md bg-brand-600 text-base font-bold text-white hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
                  >
                    {bookingSubmitting ? "Đang gửi..." : "Tiếp tục"}
                  </button>
                  {(!selectedPackage ||
                    !scheduledAt ||
                    !address.trim() ||
                    !description.trim()) && (
                    <p className="mt-2 text-sm text-muted">
                      Chọn gói, nhập thời gian, địa chỉ và mô tả công việc để tiếp tục.
                    </p>
                  )}
                  <button
                    type="button"
                    onClick={onCloseBooking}
                    className="mt-2 min-h-11 w-full rounded-md border border-border text-sm font-semibold text-text hover:bg-bg"
                  >
                    Hủy
                  </button>
                </div>
              </form>
            </div>
          </section>
        </div>
      )}

      <ServiceBookingConfirmation
        provider={provider}
        selectedPackage={selectedPackage}
        scheduledAt={scheduledAt}
        address={address}
        open={confirmOpen}
        loading={bookingSubmitting}
        onCancel={() => onConfirmOpenChange(false)}
        onConfirm={onConfirmBooking}
      />
      <ServiceBookingAuthPrompt
        open={authPromptOpen}
        servicePath={servicePath}
        onClose={() => onAuthPromptOpenChange(false)}
      />
    </>
  );
}
