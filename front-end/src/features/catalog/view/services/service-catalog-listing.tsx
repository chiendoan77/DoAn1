"use client";

import { Button } from "@/shared/ui/button";
import { Select } from "@/shared/ui/select";
import { useLayoutEffect, useRef } from "react";
import type { FormEvent, Dispatch, SetStateAction } from "react";
import { Search } from "lucide-react";
import type { PageResult } from "@/shared/model/api-types";
import type { Provider } from "@/shared/model/profile-types";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import { ProviderCard } from "@/shared/components/provider-card";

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

function CategoryBanner({ category }: { category: ServiceCategory }) {
  const banner = useRef<HTMLParagraphElement>(null);
  useLayoutEffect(() => {
    const element = banner.current;
    if (!element || typeof ResizeObserver === "undefined") return;
    const observer = new ResizeObserver(() => {
      const overflow = element.scrollWidth - element.clientWidth;
      element.style.setProperty("--start", -overflow + "px");
      element.dataset.scroll = String(overflow > 0);
    });
    observer.observe(element);
    observer.observe(element.firstElementChild!);
    return () => observer.disconnect();
  }, []);
  return (
    <div className="category-banner">
      <h1>{category.name}</h1>
      <p ref={banner}>
        <span>{category.description}</span>
      </p>
    </div>
  );
}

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
      <section id="content-start" tabIndex={-1} className="scroll-mt-28">
        <div className="mx-auto max-w-[1328px] px-4 pt-7 sm:px-6">
          <div className="grid gap-6">
            <CategoryBanner category={category} />
            <form
              onSubmit={onSearchSubmit}
              role="search"
              aria-label={`Tìm và lọc nhà cung cấp ${category.name}`}
              className="grid grid-cols-1 gap-x-3 gap-y-5 sm:grid-cols-[1fr_1fr_auto] lg:grid-cols-[minmax(0,1fr)_11rem_13rem_auto] items-end"
            >
              <div className="flex h-11 min-w-0 items-center gap-2 rounded-md border border-border bg-surface p-1 transition-colors focus-within:border-brand-500 focus-within:ring-2 focus-within:ring-brand-500/20 sm:col-span-3 lg:col-span-1">
                <Search
                  className="ml-2 h-5 w-5 shrink-0 text-muted"
                  aria-hidden="true"
                />
                <input
                  id="service-search"
                  type="search"
                  aria-label="Tìm nhà cung cấp"
                  value={search}
                  onChange={(event) => onSearchChange(event.target.value)}
                  placeholder="Tìm theo tên hoặc khu vực..."
                  className="h-full min-w-0 flex-1 bg-transparent px-1 text-sm text-text outline-none placeholder:text-muted"
                />
                <button type="submit" className="action primary sm shrink-0">
                  Tìm kiếm
                </button>
              </div>
              <label
                htmlFor="service-min-rating"
                className="floating text-xs font-bold text-muted"
              >
                <span>Đánh giá tối thiểu</span>
                <Select
                  id="service-min-rating"
                  value={minimumRating}
                  onChange={(event) =>
                    onMinimumRatingChange(event.target.value)
                  }
                  className="h-11 w-full rounded-md border border-border bg-surface px-3 text-sm font-normal text-text outline-none focus-visible:ring-2 focus-visible:ring-brand-500/30"
                >
                  <option value="">Mọi đánh giá</option>
                  <option value="4">Từ 4 sao</option>
                  <option value="4.5">Từ 4,5 sao</option>
                </Select>
              </label>
              <label
                htmlFor="service-sort"
                className="floating text-xs font-bold text-muted"
              >
                <span>Sắp xếp</span>
                <Select
                  id="service-sort"
                  value={sort}
                  onChange={(event) => onSortChange(event.target.value)}
                  className="h-11 w-full rounded-md border border-border bg-surface px-3 text-sm font-normal text-text outline-none focus-visible:ring-2 focus-visible:ring-brand-500/30"
                >
                  <option value="rating">Đánh giá cao nhất</option>
                  <option value="reviews">Nhiều đánh giá nhất</option>
                  <option value="name">Tên A-Z</option>
                </Select>
              </label>
              <button
                type="button"
                onClick={onReset}
                className="action secondary h-11"
              >
                Đặt lại
              </button>
            </form>
          </div>
        </div>
      </section>

      <section
        aria-labelledby="provider-results-title"
        className="mx-auto max-w-[1328px] px-4 py-5 sm:px-6 sm:py-6"
      >
        <h2 id="provider-results-title" className="sr-only">
          {category.name} gần bạn
        </h2>
        <div className="flex justify-end">
          <p className="shrink-0 text-sm text-muted">
            {providers.length} kết quả trên trang
          </p>
        </div>

        {error && (
          <p
            role="alert"
            className="mt-5 rounded-md border border-danger/20 bg-danger-bg p-4 text-sm text-danger"
          >
            {error}
          </p>
        )}
        {loading ? (
          <div className="mt-5 grid grid-cols-1 gap-4 lg:grid-cols-2">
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
          <div className="mt-5 grid grid-cols-1 items-start gap-4 lg:grid-cols-2">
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
            <Button
              variant="secondary"
              type="button"
              disabled={providerPage === 0}
              onClick={() => setProviderPage((value) => value - 1)}
            >
              Trước
            </Button>
            <span className="text-sm text-muted">
              Trang {providerPage + 1}/{providerResult.totalPages}
            </span>
            <Button
              variant="secondary"
              type="button"
              disabled={providerPage + 1 >= providerResult.totalPages}
              onClick={() => setProviderPage((value) => value + 1)}
            >
              Sau
            </Button>
          </nav>
        )}
      </section>
    </>
  );
}
