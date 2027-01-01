import { Suspense } from "react";
import { ResetPasswordForm } from "@/features/auth/view/password-recovery/reset-password-form";

export default function Page() {
  return (
    <Suspense
      fallback={
        <main
          id="content-start"
          className="grid min-h-screen place-items-center"
        >
          Đang tải…
        </main>
      }
    >
      <ResetPasswordForm />
    </Suspense>
  );
}
