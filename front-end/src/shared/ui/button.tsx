import { ButtonHTMLAttributes } from "react";
import {
  LoaderCircle,
  LockKeyhole,
  TriangleAlert,
  Plus,
  ArrowLeft,
  ArrowRight,
  CalendarDays,
} from "lucide-react";

type Props = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: "primary" | "secondary" | "ghost" | "cancel" | "destructive";
  size?: "sm" | "md" | "lg";
  loading?: boolean;
};

export function Button({
  variant = "primary",
  size = "md",
  loading = false,
  disabled,
  className = "",
  children,
  ...props
}: Props) {
  return (
    <button
      {...props}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={`action ${variant} ${size} ${className}`}
    >
      {loading ? (
        <>
          <LoaderCircle className="animate-spin" aria-hidden />
          Đang xử lý...
        </>
      ) : (
        <>
          {disabled ? (
            <LockKeyhole aria-hidden />
          ) : variant === "destructive" ? (
            <TriangleAlert aria-hidden />
          ) : (
            typeof children === "string" &&
            (/^Tạo|^Thêm/.test(children) ? (
              <Plus aria-hidden />
            ) : /^Quay lại/.test(children) ? (
              <ArrowLeft aria-hidden />
            ) : /^Đặt lịch/.test(children) ? (
              <CalendarDays aria-hidden />
            ) : null)
          )}
          {children}
          {!disabled && children === "Tiếp tục" && <ArrowRight aria-hidden />}
        </>
      )}
    </button>
  );
}
