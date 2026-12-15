"use client";

import type { FormEvent, Dispatch, SetStateAction } from "react";
import { Search } from "lucide-react";
import type { PageResult, Provider, ServiceCategory } from "@/lib/api";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import { ProviderCard } from "@/shared/ui/provider-card";

type Props = {
  category: ServiceCategory;
  providers: Provider[];
  providerResult: PageResult<Provider> | null;
  providerPage: number;
  setProviderPage: Dispatch<SetStateAction<number>>;
  loading: boolean;
  error: string;
  search: string;
  minimumRating: string;
  sort: string;
  selectedProvider: Provider | null;
  onSearchChange: (value: string) => void;
  onMinimumRatingChange: (value: string) => void;
  onSortChange: (value: string) => void;
  onSearchSubmit: (event: FormEvent<HTMLFormElement>) => void;
  onReset: () => void;
  onChooseProvider: (provider: Provider) => void;
};

export function ServiceCatalogListing({
  category,
  providers,
  providerResult,
  providerPage,
  setProviderPage,
  loading,
  error,
  search,
  minimumRating,
  sort,
  selectedProvider,
  onSearchChange,
  onMinimumRatingChange,
  onSortChange,
  onSearchSubmit,
  onReset,
  onChooseProvider,
}: Props) {
  return (
    <>
      <section
        id="content-start"
        tabIndex={-1}
        className="scroll-mt-28 border-b border-border bg-surface"
      >
        <div className="mx-auto max-w-[1600px] px-4 py-6 sm:px-6">
          <div className="flex flex-col gap-3 xl:flex-row xl:items-center xl:justify-between">
            <p className="text-sm font-bold text-brand-600">Danh mục dịch vụ</p>
            <form
              onSubmit={onSearchSubmit}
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
                  onChange={(event) => onSearchChange(event.target.value)}
                  placeholder="Tìm theo tên hoặc khu vực..."
                  className="h-full min-w-0 flex-1 bg-transparent px-1 text-sm text-text outline-none placeholder:text-muted"
                />
                <button
                  type="submit"
                  className="h-9 shrink-0 rounded-md bg-brand-600 px-4 text-sm font-bold text-white transition-colors hover:bg-brand-700"
                >
                  Tìm kiếm
                </button>
              </div>
              <label
                htmlFor="service-min-rating"
                className="grid gap-1.5 text-xs font-bold text-muted"
              >
                Đánh giá tối thiểu
                <select
                  id="service-min-rating"
                  value={minimumRating}
                  onChange={(event) => onMinimumRatingChange(event.target.value)}
                  className="h-11 w-full rounded-md border border-border bg-surface px-3 text-sm font-normal text-text outline-none focus-visible:ring-2 focus-visible:ring-brand-500/30"
                >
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
                  onChange={(event) => onSortChange(event.target.value)}
                  className="h-11 w-full rounded-md border border-border bg-surface px-3 text-sm font-normal text-text outline-none focus-visible:ring-2 focus-visible:ring-brand-500/30"
                >
                  <option value="rating">Đánh giá cao nhất</option>
                  <option value="reviews">Nhiều đánh giá nhất</option>
                  <option value="name">Tên A-Z</option>
                </select>
              </label>
              <button
                type="button"
                onClick={onReset}
                className="h-11 self-end rounded-md border border-border px-4 text-sm font-semibold text-text transition-colors hover:bg-brand-50"
              >
                Đặt lại
              </button>
            </form>
          </div>
          <div className="mt-4 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
            <div className="min-w-0">
              <h1 className="mt-2 break-words text-3xl font-bold tracking-tight text-text sm:text-4xl">
                {category.name}
              </h1>
              <p className="mt-3 max-w-2xl text-sm leading-7 text-muted">
                {category.description}
              </p>
            </div>
          </div>
        </div>
      </section>

      <section
        aria-labelledby="provider-results-title"
        className="mx-auto max-w-[1600px] px-4 py-5 sm:px-6 sm:py-6"
      >
        <h2 id="provider-results-title" className="sr-only">
          {category.name} gần bạn
        </h2>
        <div className="flex justify-end">
          <p className="shrink-0 text-sm text-muted">{providers.length} kết quả trên trang</p>
        </div>

        {error && (
          <p role="alert" className="mt-5 rounded-md border border-danger/20 bg-danger-bg p-4 text-sm text-danger">
            {error}
          </p>
        )}
        {loading ? (
          <div className="mt-5 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4 2xl:grid-cols-5">
            {[1, 2, 3].map((item) => (
              <Skeleton key={item} className="h-72" />
            ))}
          </div>
        ) : providers.length === 0 ? (
          <div className="mt-5">
            <EmptyState
              title="Không tìm thấy nhà cung cấp"
              description="Thử từ khóa khác hoặc đặt lại bộ lọc."
            />
          </div>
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
                  onClick={() => onChooseProvider(provider)}
                />
              );
            })}
          </div>
        )}

        {providerResult && providerResult.totalPages > 1 && (
          <nav
            aria-label="Phân trang nhà cung cấp"
            className="mt-6 flex items-center justify-center gap-3"
          >
            <button
              type="button"
              disabled={providerPage === 0}
              onClick={() => setProviderPage((value) => value - 1)}
              className="h-11 rounded-md border border-border px-4 text-sm font-semibold disabled:opacity-50"
            >
              Trước
            </button>
            <span className="text-sm text-muted">
              Trang {providerPage + 1}/{providerResult.totalPages}
            </span>
            <button
              type="button"
              disabled={providerPage + 1 >= providerResult.totalPages}
              onClick={() => setProviderPage((value) => value + 1)}
              className="h-11 rounded-md border border-border px-4 text-sm font-semibold disabled:opacity-50"
            >
              Sau
            </button>
          </nav>
        )}
      </section>
    </>
  );
}
