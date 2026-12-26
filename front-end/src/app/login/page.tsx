import { Suspense } from "react";
import { AuthForm } from "@/features/auth/view/auth-form";

export default function LoginPage() {
  return (
    <Suspense fallback={<p role="status">Đang tải biểu mẫu đăng nhập…</p>}>
      <AuthForm mode="login" />
    </Suspense>
  );
}
