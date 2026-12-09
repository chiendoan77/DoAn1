"use client";

import Link from "next/link";
import { FormEvent, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useSearchParams } from "next/navigation";
import { CalendarDays, Check, Clock3, MapPin, Search, Sparkles, X } from "lucide-react";
import {
  Booking,
  CustomerProfile,
  PageResult,
  Provider,
  ServiceCategory,
  ServicePackage,
  apiRequest,
} from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { Footer } from "@/shared/layout/footer";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Dialog } from "@/shared/ui/dialog";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import { SafeImage } from "@/shared/ui/safe-image";
import { ProviderCard } from "@/shared/ui/provider-card";
import { useToast } from "@/shared/ui/toast";
import { useSession } from "@/shared/state/session";

type Props = { category: ServiceCategory };

function minimumDateTime() {
  const date = new Date(Date.now() + 60 * 60 * 1000);
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset());
  return date.toISOString().slice(0, 16);
}

export function ServiceCatalogPage({ category }: Props) {
  const searchParams = useSearchParams();
  const toast = useToast();
  const { account, loading: sessionLoading, refresh } = useSession();
  const service = category.id;
  const servicePath = `/services/${encodeURIComponent(service)}`;
  const [providerPage, setProviderPage] = useState(0);
  const [providerResult, setProviderResult] = useState<PageResult<Provider> | null>(null);
  const [packages, setPackages] = useState<ServicePackage[]>([]);
  const [packagesLoading, setPackagesLoading] = useState(true);
  const [packagesError, setPackagesError] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [search, setSearch] = useState(searchParams.get("q") ?? "");
  const [submittedSearch, setSubmittedSearch] = useState(searchParams.get("q") ?? "");
  const [minimumRating, setMinimumRating] = useState("");
  const [submittedMinimumRating, setSubmittedMinimumRating] = useState("");
  const [sort, setSort] = useState("rating");
  const [selectedProvider, setSelectedProvider] = useState<Provider | null>(null);
  const [selectedPackage, setSelectedPackage] = useState<ServicePackage | null>(null);
  const [scheduledAt, setScheduledAt] = useState("");
  const [address, setAddress] = useState("");
  const [description, setDescription] = useState("");
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [authPromptOpen, setAuthPromptOpen] = useState(false);
  const [bookingError, setBookingError] = useState("");
  const [bookingSubmitting, setBookingSubmitting] = useState(false);
  const bookingDialogRef = useRef<HTMLElement>(null);
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const bookingOpen = Boolean(selectedProvider);

  const closeBooking = useCallback(() => {
    setSelectedProvider(null);
    setSelectedPackage(null);
    setScheduledAt("");
    setAddress("");
    setDescription("");
    setConfirmOpen(false);
  }, []);

  useEffect(() => {
    let active = true;
    void Promise.resolve().then(() => {
      if (!active) return;
      setLoading(true);
      setError("");
      const query = new URLSearchParams({ categoryId: service, page: String(providerPage), limit: "12", sort });
      if (submittedSearch.trim()) query.set("q", submittedSearch.trim());
      if (submittedMinimumRating) query.set("minRating", submittedMinimumRating);
      const endpoint = submittedSearch.trim() || submittedMinimumRating || sort !== "rating"
        ? `services/providers/search?${query}`
        : `services/${service}/providers/page?page=${providerPage}&limit=12`;
      return apiRequest<PageResult<Provider>>(endpoint)
        .then((result) => { if (active) setProviderResult(result); })
        .catch((cause: Error) => { if (active) setError(cause.message); })
        .finally(() => { if (active) setLoading(false); });
    });
    return () => { active = false; };
  }, [service, providerPage, submittedSearch, submittedMinimumRating, sort]);

  useEffect(() => {
    let active = true;
    const providerId = selectedProvider?.id;
    void Promise.resolve().then(() => {
      if (!active) return;
      if (!providerId) {
        setPackages([]);
        setPackagesLoading(false);
        setPackagesError("");
        return;
      }
      setPackagesLoading(true);
      setPackagesError("");
      return apiRequest<PageResult<ServicePackage>>(
        `catalog/packages?categoryId=${encodeURIComponent(service)}&providerId=${encodeURIComponent(providerId)}&page=0&size=100&sort=price&direction=ASC`,
      )
        .then((result) => { if (active) setPackages(result.content); })
        .catch((cause: Error) => { if (active) setPackagesError(cause.message); })
        .finally(() => { if (active) setPackagesLoading(false); });
    });
    return () => { active = false; };
  }, [service, selectedProvider?.id]);

  useEffect(() => {
    if (!bookingOpen) return;
    const previousOverflow = document.body.style.overflow;
    const previouslyFocused = document.activeElement instanceof HTMLElement
      ? document.activeElement
      : null;
    document.body.style.overflow = "hidden";
    closeButtonRef.current?.focus();

    function trapFocus(event: KeyboardEvent) {
      if (event.key === "Escape" && !confirmOpen) {
        event.preventDefault();
        closeBooking();
        return;
      }
      if (event.key !== "Tab" || confirmOpen) return;

      const focusable = bookingDialogRef.current?.querySelectorAll<HTMLElement>(
        'a[href], button:not([disabled]), input:not([disabled]), textarea:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])',
      );
      if (!focusable?.length) {
        event.preventDefault();
        bookingDialogRef.current?.focus();
        return;
      }

      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }

    window.addEventListener("keydown", trapFocus);
    return () => {
      window.removeEventListener("keydown", trapFocus);
      document.body.style.overflow = previousOverflow;
      previouslyFocused?.focus();
    };
  }, [bookingOpen, closeBooking, confirmOpen]);

  const providers = useMemo(() => {
    const filtered = providerResult?.content ?? [];
    if (sort === "rating") return [...filtered].sort((a, b) => b.rating - a.rating);
    if (sort === "reviews") return [...filtered].sort((a, b) => b.reviewCount - a.reviewCount);
    return [...filtered].sort((a, b) => a.fullName.localeCompare(b.fullName, "vi"));
  }, [providerResult, sort]);

  const visiblePackages = useMemo(() => {
    return packages.filter((item) => item.providerId === selectedProvider?.id);
  }, [packages, selectedProvider]);

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setProviderPage(0);
    setSubmittedSearch(search.trim());
    setSubmittedMinimumRating(minimumRating);
  }

  function deselectProvider() {
    closeBooking();
  }

  function prepareBooking(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedProvider || !selectedPackage || !scheduledAt || !address.trim() || !description.trim()) {
      setBookingError("Vui lòng chọn gói và nhập đầy đủ thời gian, địa chỉ và mô tả công việc.");
      return;
    }
    setBookingError("");
    setConfirmOpen(true);
  }

  async function confirmBooking() {
    if (!selectedProvider || !selectedPackage || !scheduledAt) return;
    setBookingSubmitting(true);
    setBookingError("");
    try {
      const booking = await apiRequest<Booking>("bookings", {
        method: "POST",
        body: JSON.stringify({
          packageId: selectedPackage.id,
          scheduledAt: new Date(scheduledAt).toISOString(),
          address: address.trim(),
          description: description.trim().slice(0, 1000),
        }),
      });
      toast.success(booking.status === "PENDING_ADMIN_REVIEW"
        ? "Lịch hẹn đang chờ quản trị viên duyệt trước khi chuyển tới nhà cung cấp."
        : "Đã gửi yêu cầu đặt lịch.");
      closeBooking();
    } catch (cause) {
      setBookingError(cause instanceof Error ? cause.message : "Không thể tạo lịch hẹn.");
    } finally {
      setBookingSubmitting(false);
    }
  }

  async function chooseProvider(provider: Provider) {
    const currentAccount = sessionLoading ? await refresh() : account;
    if (!currentAccount) {
      setAuthPromptOpen(true);
      return;
    }

    closeBooking();
    setSelectedProvider(provider);
    setBookingError("");
    try {
      const profile = await apiRequest<CustomerProfile>("customer/profile").catch(() => null);
      setAddress(profile?.defaultAddress ?? "");
    } catch (cause) {
      setBookingError(cause instanceof Error ? cause.message : "Không tải được hồ sơ khách hàng.");
    }
  }

  function choosePackage(item: ServicePackage) {
    if (!selectedProvider || item.providerId !== selectedProvider.id) return;
    setSelectedPackage(item);
    setBookingError("");
  }

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />

      <section id="content-start" tabIndex={-1} className="scroll-mt-28 border-b border-border bg-surface">
        <div className="mx-auto max-w-[1600px] px-4 py-6 sm:px-6">
          <div className="flex flex-col gap-3 xl:flex-row xl:items-center xl:justify-between">
            <p className="text-sm font-bold text-brand-600">Danh mục dịch vụ</p>
            <form
              onSubmit={submitSearch}
              role="search"
              aria-label={`Tìm và lọc nhà cung cấp ${category.name}`}
              className="grid gap-3 sm:grid-cols-[minmax(0,1fr)_minmax(0,1fr)_auto] xl:w-[46rem] xl:flex-none xl:grid-cols-[18rem_10rem_10rem_auto] xl:items-end"
            >
              <div className="flex h-11 min-w-0 items-center gap-2 rounded-lg border border-border bg-bg p-1.5 transition-colors focus-within:border-brand-500 focus-within:ring-2 focus-within:ring-brand-500/20 sm:col-span-3 xl:col-span-1">
                <Search className="ml-2 h-5 w-5 shrink-0 text-muted" aria-hidden="true" />
                <input
                  id="service-search"
                  type="search"
                  aria-label="Tìm nhà cung cấp"
                  value={search}
                  onChange={(event) => setSearch(event.target.value)}
                  placeholder="Tìm theo tên hoặc khu vực..."
                  className="h-full min-w-0 flex-1 bg-transparent px-1 text-sm text-text outline-none placeholder:text-muted"
                />
                <button type="submit" className="h-9 shrink-0 rounded-md bg-brand-600 px-4 text-sm font-bold text-white transition-colors hover:bg-brand-700">
                  Tìm kiếm
                </button>
              </div>
              <label htmlFor="service-min-rating" className="grid gap-1.5 text-xs font-bold text-muted">
                Đánh giá tối thiểu
                <select id="service-min-rating" value={minimumRating} onChange={(event) => setMinimumRating(event.target.value)} className="h-11 w-full rounded-md border border-border bg-surface px-3 text-sm font-normal text-text outline-none focus-visible:ring-2 focus-visible:ring-brand-500/30">
                  <option value="">Mọi đánh giá</option>
                  <option value="4">Từ 4 sao</option>
                  <option value="4.5">Từ 4,5 sao</option>
                </select>
              </label>
              <label htmlFor="service-sort" className="grid gap-1.5 text-xs font-bold text-muted">
                Sắp xếp
                <select
                  id="service-sort"
                  value={sort}
                  onChange={(event) => setSort(event.target.value)}
                  className="h-11 w-full rounded-md border border-border bg-surface px-3 text-sm font-normal text-text outline-none focus-visible:ring-2 focus-visible:ring-brand-500/30"
                >
                  <option value="rating">Đánh giá cao nhất</option>
                  <option value="reviews">Nhiều đánh giá nhất</option>
                  <option value="name">Tên A-Z</option>
                </select>
              </label>
              <button type="button" onClick={() => { setSearch(""); setSubmittedSearch(""); setMinimumRating(""); setSubmittedMinimumRating(""); setProviderPage(0); setSort("rating"); }} className="h-11 self-end rounded-md border border-border px-4 text-sm font-semibold text-text transition-colors hover:bg-brand-50">
                Đặt lại
              </button>
            </form>
          </div>
          <div className="mt-4 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
            <div className="min-w-0">
              <h1 className="mt-2 break-words text-3xl font-bold tracking-tight text-text sm:text-4xl">{category.name}</h1>
              <p className="mt-3 max-w-2xl text-sm leading-7 text-muted">{category.description}</p>
            </div>
          </div>
        </div>
      </section>

      <section aria-labelledby="provider-results-title" className="mx-auto max-w-[1600px] px-4 py-5 sm:px-6 sm:py-6">
        <h2 id="provider-results-title" className="sr-only">{category.name} gần bạn</h2>
        <div className="flex justify-end">
          <p className="shrink-0 text-sm text-muted">{providers.length} kết quả trên trang</p>
        </div>

        {error && <p role="alert" className="mt-5 rounded-md border border-danger/20 bg-danger-bg p-4 text-sm text-danger">{error}</p>}
        {loading ? (
          <div className="mt-5 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4 2xl:grid-cols-5">
            {[1, 2, 3].map((item) => <Skeleton key={item} className="h-72" />)}
          </div>
        ) : providers.length === 0 ? (
          <div className="mt-5"><EmptyState title="Không tìm thấy nhà cung cấp" description="Thử từ khóa khác hoặc đặt lại bộ lọc." /></div>
        ) : (
          <div className="mt-5 grid grid-cols-1 items-start gap-4 sm:grid-cols-2 xl:grid-cols-4 2xl:grid-cols-5">
            {providers.map((provider) => {
              const isSelected = selectedProvider?.id === provider.id;
              return (
                <ProviderCard
                  key={provider.id}
                  imageUrl={provider.imageUrl}
                  rating={provider.rating}
                  reviewCount={provider.reviewCount}
                  name={provider.fullName}
                  address={provider.address}
                  description={provider.description}
                  selected={isSelected}
                  onClick={() => {
                    if (isSelected) {
                      deselectProvider();
                      return;
                    }
                    void chooseProvider(provider);
                  }}
                />
              );
            })}
          </div>
        )}

        {providerResult && providerResult.totalPages > 1 && (
          <nav aria-label="Phân trang nhà cung cấp" className="mt-6 flex items-center justify-center gap-3">
            <button type="button" disabled={providerPage === 0} onClick={() => setProviderPage((value) => value - 1)} className="h-11 rounded-md border border-border px-4 text-sm font-semibold disabled:opacity-50">Trước</button>
            <span className="text-sm text-muted">Trang {providerPage + 1}/{providerResult.totalPages}</span>
            <button type="button" disabled={providerPage + 1 >= providerResult.totalPages} onClick={() => setProviderPage((value) => value + 1)} className="h-11 rounded-md border border-border px-4 text-sm font-semibold disabled:opacity-50">Sau</button>
          </nav>
        )}

      </section>

      {selectedProvider && (
        <div
          className="fixed inset-0 z-50 overflow-y-auto bg-text/50 p-4 sm:p-6"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) closeBooking();
          }}
        >
          <section
            ref={bookingDialogRef}
            role="dialog"
            aria-modal="true"
            aria-labelledby="booking-dialog-title"
            tabIndex={-1}
            lang="vi-VN"
            className="mx-auto my-2 grid max-h-[calc(100vh-32px)] w-full max-w-4xl overflow-hidden rounded-lg bg-surface shadow-md sm:my-6 sm:max-h-[calc(100vh-48px)] lg:my-auto lg:grid-cols-[minmax(14rem,0.65fr)_minmax(0,1.35fr)]"
          >
              <aside className="flex min-h-0 flex-col bg-brand-50">
                <SafeImage src={selectedProvider.imageUrl} alt={selectedProvider.fullName} className="aspect-[16/7] max-h-56 w-full" />
                <div className="grid gap-1.5 p-4">
                <p className="text-sm font-semibold text-brand-700">Nhà cung cấp</p>
                <h3 className="text-lg font-bold text-text">{selectedProvider.fullName}</h3>
                <p className="text-sm text-muted">{selectedPackage?.name ?? "Chưa chọn gói dịch vụ"}</p>
                {selectedPackage && (
                  <p className="whitespace-nowrap text-xl font-bold text-brand-700">
                    {new Intl.NumberFormat("vi-VN").format(selectedPackage.price)} ₫
                  </p>
                )}
              </div>
            </aside>
            <div className="min-h-0 overflow-y-auto">
              <header className="flex items-start justify-between border-b border-border px-4 py-3">
                <div>
                  <p className="text-sm font-bold text-brand-600">Gửi yêu cầu</p>
                  <h2 id="booking-dialog-title" className="mt-1 text-xl font-bold text-text">Đặt lịch dịch vụ</h2>
                </div>
                <button
                  ref={closeButtonRef}
                  type="button"
                  onClick={closeBooking}
                  aria-label="Đóng cửa sổ đặt lịch"
                  className="grid h-10 w-10 place-items-center rounded-md text-muted hover:bg-brand-50 hover:text-brand-700"
                >
                  <X className="h-5 w-5" />
                </button>
              </header>
              <form onSubmit={prepareBooking} className="grid gap-3 p-4">
                <section aria-labelledby="booking-packages-title" className="grid gap-2">
                  <h3 id="booking-packages-title" className="font-bold text-text">Chọn gói dịch vụ</h3>
                  {packagesError ? (
                    <p role="alert" className="rounded-md border border-danger/20 bg-danger-bg p-4 text-sm text-danger">{packagesError}</p>
                  ) : packagesLoading ? (
                    <div className="grid grid-cols-1 items-stretch gap-4 sm:grid-cols-2" role="status" aria-label="Đang tải gói dịch vụ">
                      {[1, 2].map((item) => <Skeleton key={item} className="h-64" />)}
                    </div>
                  ) : visiblePackages.length === 0 ? (
                    <EmptyState title="Nhà cung cấp chưa có gói được duyệt" description="Hãy chọn nhà cung cấp khác hoặc quay lại sau." />
                  ) : (
                    <div className="grid gap-2">
                      {visiblePackages.map((item) => {
                        const isPackageSelected = selectedPackage?.id === item.id;
                        return (
                          <button
                              key={item.id}
                              type="button"
                              onClick={() => choosePackage(item)}
                              aria-pressed={isPackageSelected}
                              aria-label={`${isPackageSelected ? "Đã chọn gói này" : "Chọn gói này"}: ${item.name}`}
                              className={`flex min-h-14 w-full items-center gap-3 rounded-md border px-3 py-2 text-left transition-colors ${isPackageSelected ? "border-brand-600 bg-brand-50" : "border-border bg-surface hover:border-brand-500"}`}
                            >
                              <span className={`grid h-6 w-6 shrink-0 place-items-center rounded-full border ${isPackageSelected ? "border-brand-600 bg-brand-600 text-white" : "border-border bg-surface text-transparent"}`}>
                                <Check className="h-4 w-4" aria-hidden="true" />
                              </span>
                              <span className="min-w-0 flex-1">
                                <span className="block truncate text-sm font-bold text-text">{item.name}</span>
                                <span className="mt-0.5 block truncate text-xs text-muted">{item.description}</span>
                              </span>
                              <span className="shrink-0 text-right">
                                <span className="block whitespace-nowrap text-sm font-bold text-brand-700">{new Intl.NumberFormat("vi-VN").format(item.price)} ₫</span>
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
                    onChange={(event) => setScheduledAt(event.target.value)}
                  />
                </FormField>
                <FormField htmlFor="bookingAddress" label="Địa chỉ thực hiện">
                  <Input
                    id="bookingAddress"
                    required
                    maxLength={500}
                    value={address}
                    icon={<MapPin />}
                    onChange={(event) => setAddress(event.target.value)}
                  />
                </FormField>
                <FormField htmlFor="bookingDescription" label="Mô tả công việc">
                  <div className="group relative">
                    <Sparkles aria-hidden="true" className="pointer-events-none absolute left-3.5 top-3.5 h-5 w-5 text-muted transition-colors group-focus-within:text-brand-600" />
                    <textarea
                      id="bookingDescription"
                      required
                      maxLength={1000}
                      rows={3}
                      value={description}
                      onChange={(event) => setDescription(event.target.value)}
                      className="w-full resize-y rounded-md border border-border bg-surface py-3 pl-11 pr-3.5 text-base text-text outline-none transition focus:border-brand-500 focus:ring-2 focus:ring-brand-500/20"
                    />
                  </div>
                </FormField>
                {bookingError && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm text-danger">{bookingError}</p>}
                <div>
                  <button
                    type="submit"
                    disabled={bookingSubmitting || !selectedPackage || !scheduledAt || !address.trim() || !description.trim()}
                    className="h-12 w-full rounded-md bg-brand-600 text-base font-bold text-white hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
                  >
                    {bookingSubmitting ? "Đang gửi..." : "Tiếp tục"}
                  </button>
                  {(!selectedPackage || !scheduledAt || !address.trim() || !description.trim()) && (
                    <p className="mt-2 text-sm text-muted">Chọn gói, nhập thời gian, địa chỉ và mô tả công việc để tiếp tục.</p>
                  )}
                  <button type="button" onClick={closeBooking} className="mt-2 min-h-11 w-full rounded-md border border-border text-sm font-semibold text-text hover:bg-bg">
                    Hủy
                  </button>
                </div>
              </form>
            </div>
          </section>
        </div>
      )}

      {selectedProvider && selectedPackage && (
        <ConfirmDialog
          open={confirmOpen}
          title="Gửi yêu cầu đặt lịch?"
          description="Kiểm tra lại gói, thời gian, địa chỉ và mô tả công việc."
          confirmLabel="Gửi yêu cầu"
          loading={bookingSubmitting}
          onCancel={() => setConfirmOpen(false)}
          onConfirm={() => void confirmBooking()}
        >
          <dl className="grid gap-3 rounded-md border border-border bg-bg p-4 text-sm">
            <div><dt className="text-muted">Gói</dt><dd className="mt-1 font-bold">{selectedPackage.name}</dd></div>
            <div><dt className="text-muted">Thời gian</dt><dd className="mt-1">{scheduledAt ? new Date(scheduledAt).toLocaleString("vi-VN") : ""}</dd></div>
            <div><dt className="text-muted">Địa chỉ</dt><dd className="mt-1">{address}</dd></div>
          </dl>
        </ConfirmDialog>
      )}

      <Dialog
        open={authPromptOpen}
        id="booking-auth-dialog"
        title="Đăng nhập để đặt lịch"
        description="Bạn cần đăng nhập hoặc tạo tài khoản khách hàng trước khi đặt lịch."
        onClose={() => setAuthPromptOpen(false)}
      >
        <div className="grid gap-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <Link
              href={`/login?next=${encodeURIComponent(servicePath)}`}
              className="flex min-h-11 items-center justify-center rounded-md bg-brand-600 px-4 text-sm font-bold text-white hover:bg-brand-700"
            >
              Đăng nhập
            </Link>
            <Link
              href={`/register?role=CUSTOMER&next=${encodeURIComponent(servicePath)}`}
              className="flex min-h-11 items-center justify-center rounded-md border border-brand-600 px-4 text-sm font-bold text-brand-700 hover:bg-brand-50"
            >
              Đăng ký khách hàng
            </Link>
          </div>
          <button
            type="button"
            onClick={() => setAuthPromptOpen(false)}
            className="min-h-11 rounded-md border border-border px-4 text-sm font-semibold text-muted hover:bg-bg"
          >
            Để sau
          </button>
        </div>
      </Dialog>

      <Footer />
    </main>
  );
}
