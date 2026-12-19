import { forwardRef, TextareaHTMLAttributes } from "react";

type Props = TextareaHTMLAttributes<HTMLTextAreaElement> & { invalid?: boolean };

export const Textarea = forwardRef<HTMLTextAreaElement, Props>(function Textarea(
  { invalid = false, className = "", ...props },
  ref,
) {
  return (
    <textarea
      {...props}
      ref={ref}
      aria-invalid={invalid || undefined}
      className={`min-h-24 w-full resize-y rounded-md border bg-surface px-3 py-3 text-base text-text outline-none placeholder:text-muted ${
        invalid ? "border-danger" : "border-[color:var(--color-border-control)]"
      } focus:border-focus focus:ring-2 focus:ring-brand-500/20 ${className}`}
    />
  );
});
