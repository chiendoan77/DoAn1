"use client";

import { ReactNode, useLayoutEffect, useRef } from "react";

type Props = {
  open: boolean;
  title: string;
  id?: string;
  description?: string;
  onClose: () => void;
  children: ReactNode;
};

export function Dialog({
  open,
  title,
  id,
  description,
  onClose,
  children,
}: Props) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleId = id ? `${id}-title` : "dialog-title";
  const descriptionId = id ? `${id}-description` : "dialog-description";

  useLayoutEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog || !open) return;
    if (!dialog.open) dialog.showModal();
    // Next.js can hide a route while keeping its modal in the DOM.
    return () => {
      if (dialog.open) dialog.close();
    };
  }, [open]);

  return (
    <dialog
      ref={dialogRef}
      id={id}
      aria-labelledby={titleId}
      aria-describedby={description ? descriptionId : undefined}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onClose={(event) => {
        if (open && !event.currentTarget.open) onClose();
      }}
      className="m-auto max-h-[calc(100vh-32px)] w-[calc(100%-32px)] max-w-xl rounded-xl border-2 border-border-strong bg-surface p-0 text-text shadow-lg"
    >
      <div className="border-b border-border px-5 py-4">
        <h2 id={titleId} className="text-xl font-bold">
          {title}
        </h2>
        {description && (
          <p id={descriptionId} className="mt-1 text-sm text-muted">
            {description}
          </p>
        )}
      </div>
      <div className="p-5">{children}</div>
    </dialog>
  );
}
