"use client";

import { Star, MapPin } from "lucide-react";
import { SafeImage } from "@/shared/ui/safe-image";

type ProviderCardProps = {
  imageUrl: string;
  rating: number;
  reviewCount?: number;
  name: string;
  address: string;
  description: string;
  selected: boolean;
  onClick: () => void;
};

export function ProviderCard({
  imageUrl,
  rating,
  reviewCount = 0,
  name,
  address,
  description,
  selected,
  onClick,
}: ProviderCardProps) {
  const safeRating = Math.max(0, Math.min(5, rating));
  const formattedRating = Number.isInteger(safeRating)
    ? safeRating.toFixed(0)
    : safeRating.toFixed(1);

  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={selected}
      aria-label={`${selected ? "Bỏ chọn" : "Chọn"} nhà cung cấp ${name}, ${formattedRating} sao, ${reviewCount} đánh giá, ${address}`}
      className={`group relative flex min-h-[360px] w-full min-w-0 appearance-none flex-col overflow-hidden rounded-2xl border bg-white p-0 text-left transition-[transform,box-shadow,border-color] duration-200 ease-out hover:-translate-y-0.5 hover:shadow-lg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 focus-visible:ring-offset-2 ${
        selected
          ? "border-brand-600 ring-2 ring-brand-600"
          : "border-border shadow-sm"
      }`}
    >
      <span className="relative block h-[180px] w-full shrink-0 overflow-hidden bg-surface-muted sm:h-[190px]">
        <SafeImage
          src={imageUrl}
          alt={name}
          className="h-full w-full object-cover transition-transform duration-300 ease-out group-hover:scale-[1.03]"
        />
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 bg-white"
          style={{
            clipPath: "polygon(0 0, 6% 0, 44% 100%, 0 100%)",
          }}
        />
      </span>

      <span className="flex flex-1 flex-col p-4">
        <span className="block space-y-2">
          <span className="block text-base font-medium text-text-secondary">
            {formattedRating} sao
            {reviewCount > 0 && ` (${reviewCount} đánh giá)`}
          </span>

          <span aria-hidden="true" className="flex items-center gap-1">
            {Array.from({ length: 5 }).map((_, index) => {
              const filled = index < Math.floor(safeRating);
              return (
                <Star
                  key={index}
                  className={`h-5 w-5 ${
                    filled
                      ? "fill-amber-400 text-amber-400"
                      : "fill-transparent text-muted"
                  }`}
                />
              );
            })}
          </span>

          <span className="block line-clamp-1 text-lg font-bold text-text transition-colors group-hover:text-brand-600">
            {name}
          </span>

          <span className="flex items-center gap-1.5 text-sm text-text-secondary">
            <MapPin className="h-4 w-4 shrink-0 text-muted" />
            <span className="line-clamp-1">{address}</span>
          </span>
        </span>

        <span className="mt-3 line-clamp-2 text-sm leading-relaxed text-muted">
          {description || "Chưa có mô tả chi tiết cho nhà cung cấp này."}
        </span>
      </span>
    </button>
  );
}
