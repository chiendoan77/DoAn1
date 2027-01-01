import { ImageIcon, UserRound } from "lucide-react";
import { SafeImage } from "@/shared/ui/safe-image";

type Props = {
  currentImageUrl?: string | null;
  selectedImageUrl?: string | null;
  imageClassName?: string;
};

type PreviewProps = {
  label: string;
  imageUrl?: string | null;
  emptyText: string;
  imageClassName?: string;
};

export function ProfileImagePreview({
  label,
  imageUrl,
  emptyText,
  imageClassName = "aspect-[4/3] w-full rounded-md",
}: PreviewProps) {
  return (
    <figure className="min-w-0">
      <figcaption className="mb-1.5 text-xs font-semibold text-muted">
        {label}
      </figcaption>
      {imageUrl ? (
        <SafeImage
          src={imageUrl}
          alt={label}
          className={imageClassName}
          placeholderIcon={
            imageClassName.includes("avatar") ? (
              <UserRound size={32} className="text-muted" aria-hidden />
            ) : undefined
          }
        />
      ) : (
        <div
          role="img"
          aria-label={`${label}: ${emptyText.toLowerCase()}`}
          className={`${imageClassName} grid place-items-center gap-1 bg-bg px-2 py-3 text-center text-xs text-muted`}
        >
          {imageClassName.includes("avatar") ? (
            <UserRound size={32} aria-hidden />
          ) : (
            <>
              <ImageIcon className="h-5 w-5" aria-hidden="true" />
              <span>{emptyText}</span>
            </>
          )}
        </div>
      )}
    </figure>
  );
}

export function ProfileImageComparison({
  currentImageUrl,
  selectedImageUrl,
  imageClassName,
}: Props) {
  return (
    <div className="grid grid-cols-2 gap-3">
      <ProfileImagePreview
        label="Ảnh có sẵn"
        imageUrl={currentImageUrl}
        emptyText="Chưa có ảnh"
        imageClassName={imageClassName}
      />
      <ProfileImagePreview
        label="Ảnh đang chọn"
        imageUrl={selectedImageUrl}
        emptyText="Chưa chọn ảnh"
        imageClassName={imageClassName}
      />
    </div>
  );
}
