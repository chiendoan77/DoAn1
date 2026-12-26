"use client";

/* eslint-disable @next/next/no-img-element */
import { ReactNode, useState } from "react";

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
          aria-hidden={alt ? undefined : true}
          aria-label={`${alt}: ${hasSource ? "Không tải được ảnh" : "Chưa có ảnh"}`}
          className="relative grid h-full w-full place-items-center"
        >
          {placeholderIcon ?? (
            <img
              alt=""
              className="absolute inset-0 h-full w-full object-cover"
              src="/art/worker.webp"
            />
          )}
          <span className="sr-only">
            {hasSource ? "Không tải được ảnh" : "Chưa có ảnh"}
          </span>
        </div>
      )}
    </div>
  );
}
