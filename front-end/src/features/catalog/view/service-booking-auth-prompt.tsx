import Link from "next/link";
import { Dialog } from "@/shared/ui/dialog";

type AuthPromptProps = {
  open: boolean;
  servicePath: string;
  onClose: () => void;
};

export function ServiceBookingAuthPrompt({
  open,
  servicePath,
  onClose,
}: AuthPromptProps) {
  return (
    <Dialog
      open={open}
      id="booking-auth-dialog"
      title="Đăng nhập để đặt lịch"
      description="Bạn cần đăng nhập hoặc tạo tài khoản khách hàng trước khi đặt lịch."
      onClose={onClose}
    >
      <div className="grid gap-4">
        <div className="grid gap-3 sm:grid-cols-2">
          <Link
            href={`/login?next=${encodeURIComponent(servicePath)}`}
            onNavigate={onClose}
            className="action primary"
          >
            Đăng nhập
          </Link>
          <Link
            href={`/register?role=CUSTOMER&next=${encodeURIComponent(servicePath)}`}
            onNavigate={onClose}
            className="action secondary"
          >
            Đăng ký khách hàng
          </Link>
        </div>
        <button
          type="button"
          onClick={onClose}
          className="action cancel"
        >
          Để sau
        </button>
      </div>
    </Dialog>
  );
}
