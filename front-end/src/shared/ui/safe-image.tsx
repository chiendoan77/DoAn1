"use client";

/* eslint-disable @next/next/no-img-element */
import { ReactNode, useState } from "react";
import { House } from "lucide-react";

type Props = {
  src?: string | null;
  alt: string;
  className: string;
  placeholderIcon?: ReactNode;
};

export function SafeImage({ src, alt, className, placeholderIcon }: Props) {
  const [failedSrc, setFailedSrc] = useState<string | null>(null);
  const hasSource = Boolean(src?.trim());
  const hasImage = hasSource && failedSrc !== src;

  return (
    <div className={`overflow-hidden bg-brand-50 ${className}`}>
      {hasImage ? (
        <img
          src={src ?? ""}
          alt={alt}
          loading="lazy"
          className="h-full w-full object-cover"
          onError={() => setFailedSrc(src ?? "")}
        />
      ) : (
        <div
          role="img"
          aria-label={`${alt}: ${hasSource ? "Không tải được ảnh" : "Chưa có ảnh"}`}
          className="grid h-full w-full content-center justify-items-center gap-2 text-brand-700"
        >
          {placeholderIcon ?? <House className="h-10 w-10" aria-hidden="true" />}
          <span className="text-xs font-medium text-muted">
            {hasSource ? "Không tải được ảnh" : "Chưa có ảnh"}
          </span>
        </div>
      )}
    </div>
  );
}
