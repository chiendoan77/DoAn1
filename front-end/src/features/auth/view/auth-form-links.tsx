import Link from "next/link";

type Props = {
  mode: "login" | "register";
};

export function AuthFormLinks({ mode }: Props) {
  const isRegister = mode === "register";

  return (
    <>
      {mode === "login" && (
        <p className="mt-4 text-right text-sm">
          <Link
            className="font-semibold text-brand-700 underline"
            href="/forgot-password"
          >
            Quên mật khẩu?
          </Link>
        </p>
      )}
      <p className="mt-4 text-center text-sm text-muted">
        {isRegister ? "Đã có tài khoản?" : "Chưa có tài khoản?"}{" "}
        <Link
          className="font-bold text-brand-700 underline"
          href={isRegister ? "/login" : "/register"}
        >
          {isRegister ? "Đăng nhập" : "Đăng ký"}
        </Link>
      </p>
    </>
  );
}
