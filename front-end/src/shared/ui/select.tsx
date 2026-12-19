import { forwardRef, SelectHTMLAttributes } from "react";

type Props = SelectHTMLAttributes<HTMLSelectElement> & { invalid?: boolean };

export const Select = forwardRef<HTMLSelectElement, Props>(function Select(
  { invalid = false, className = "", children, ...props },
  ref,
) {
  return (
    <select
      {...props}
      ref={ref}
      aria-invalid={invalid || undefined}
      className={`h-12 w-full rounded-md border bg-surface px-3 text-base text-text outline-none ${
        invalid ? "border-danger" : "border-[color:var(--color-border-control)]"
      } focus:border-focus focus:ring-2 focus:ring-brand-500/20 ${className}`}
    >
      {children}
    </select>
  );
});
