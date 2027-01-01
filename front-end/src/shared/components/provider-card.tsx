"use client";

import { Star, MapPin, CalendarDays } from "lucide-react";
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
      className="provider-card"
    >
      <SafeImage src={imageUrl} alt={name} className="provider-photo" />
      <span className="provider-info">
        <strong className="line-clamp-2">{name}</strong>
        <span className="flex flex-wrap items-center gap-1 text-xs" aria-hidden>
          <span className="flex">
            {Array.from({ length: 5 }, (_, index) => (
              <Star
                key={index}
                size={14}
                className={
                  index < Math.round(safeRating)
                    ? "fill-amber-400 text-amber-400"
                    : "text-muted"
                }
              />
            ))}
          </span>
          {formattedRating} ({reviewCount})
        </span>
        <span className="sr-only">
          {formattedRating} sao{reviewCount > 0 && ` (${reviewCount} đánh giá)`}
        </span>
        <span className="flex items-center gap-1 text-text-secondary">
          <MapPin size={15} className="shrink-0" aria-hidden />
          <span className="line-clamp-1">{address}</span>
        </span>
        <span className="line-clamp-2 text-muted">
          {description || "Chưa có mô tả chi tiết cho nhà cung cấp này."}
        </span>
        <span className="action primary">
          <CalendarDays aria-hidden />
          Đặt lịch ngay
        </span>
      </span>
    </button>
  );
}
