"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  Account,
  CustomerProfile,
  apiRequest,
  profileImageValidationError,
  uploadProfileImage,
} from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { ProfileImagePreview } from "@/shared/ui/profile-image-comparison";
import { Skeleton } from "@/shared/ui/skeleton";
import { useToast } from "@/shared/ui/toast";
import { useProfileImageFile } from "@/shared/hooks/use-profile-image-file";

export function AccountProfilePage() {
  const router = useRouter();
  const toast = useToast();
  const [account, setAccount] = useState<Account | null>(null);
  const [profile, setProfile] = useState<CustomerProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [imageError, setImageError] = useState("");
  const { file: imageFile, previewUrl, selectFile } = useProfileImageFile();

  const loadProfile = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const current = await apiRequest<Account>("me");
      if (current.role !== "CUSTOMER") {
        router.replace(
          current.role === "PROVIDER" ? "/provider-dashboard/profile" : "/admin/providers",
        );
        return;
      }
      setAccount(current);
      try {
        setProfile(await apiRequest<CustomerProfile>("customer/profile"));
      } catch (cause) {
        if (cause instanceof Error && cause.message.includes("Hồ sơ khách hàng")) {
          setProfile({
            displayName: current.fullName,
            phoneNumber: current.phoneNumber,
            defaultAddress: "",
          });
        } else {
          throw cause;
        }
      }
    } catch (cause) {
      if (cause instanceof Error && cause.message.includes("đăng nhập")) {
        router.replace("/login?next=/account");
        return;
      }
      setError(cause instanceof Error ? cause.message : "Không tải được hồ sơ cá nhân.");
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    void Promise.resolve().then(loadProfile);
  }, [loadProfile]);

  async function saveProfile(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!profile) return;
    setSaving(true);
    setError("");
    try {
      let avatarUrl = profile.avatarUrl ?? null;
      if (imageFile) {
        avatarUrl = (await uploadProfileImage("customer/profile/avatar", imageFile)).imageUrl;
      }
      const updatedProfile = await apiRequest<CustomerProfile>("customer/profile", {
        method: "PUT",
        body: JSON.stringify({ ...profile, avatarUrl }),
      });
      setProfile(updatedProfile);
      selectFile(null);
      setImageError("");
      toast.success("Đã lưu hồ sơ khách hàng.");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không cập nhật được hồ sơ cá nhân.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="min-h-screen bg-bg">
      <SiteHeader />
      <div className="mx-auto grid w-full max-w-[1600px] grid-cols-1 items-start gap-6 px-4 py-8 sm:px-6 2xl:grid-cols-[minmax(0,1fr)_minmax(0,48rem)_minmax(0,1fr)] 2xl:py-12">
        {profile && (
          <aside aria-label="Ảnh hồ sơ hiện tại" className="hidden min-w-0 2xl:col-start-1 2xl:row-start-1 2xl:block 2xl:pt-40">
            <ProfileImagePreview
              label="Ảnh có sẵn"
              imageUrl={profile.avatarUrl}
              emptyText="Chưa có ảnh"
              imageClassName="aspect-[4/3] w-full rounded-md"
            />
          </aside>
        )}
      <main id="main-content" className="mx-auto w-full max-w-3xl min-w-0 2xl:col-start-2 2xl:row-start-1">
        <Link id="content-start" href="/history" className="scroll-mt-28 text-sm font-semibold text-brand-700 underline">
          Quay lại lịch sử hoạt động
        </Link>
        <p className="mt-6 text-sm font-bold text-brand-700">Tài khoản</p>
        <h1 className="mt-2 text-3xl font-bold text-text">Hồ sơ cá nhân</h1>
        <p className="mt-2 text-sm leading-6 text-muted">
          Cập nhật thông tin liên hệ và địa chỉ mặc định dùng khi đặt dịch vụ.
        </p>

        {loading ? (
          <div className="mt-8 space-y-4" role="status" aria-busy="true" aria-label="Đang tải hồ sơ">
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
          </div>
        ) : error && !profile ? (
          <div className="mt-8 rounded-md border border-danger/30 bg-danger-bg p-5">
            <p role="alert" className="text-sm text-danger">{error}</p>
            <Button type="button" className="mt-4" onClick={() => void loadProfile()}>
              Thử lại
            </Button>
          </div>
        ) : profile ? (
          <form
            onSubmit={saveProfile}
            className="mt-8 space-y-5 rounded-lg border border-border bg-surface p-5 sm:p-7"
          >
            <p className="text-sm text-muted">Email tài khoản: <strong className="text-text">{account?.email}</strong></p>
            <FormField
              htmlFor="customer-avatar"
              label="Ảnh đại diện"
              error={imageError}
              helper="URL ảnh có thể truy cập công khai; JPEG, PNG hoặc WebP, tối đa 5 MB."
            >
              <input
                id="customer-avatar"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                className="block min-h-11 w-full rounded-md border border-border bg-surface px-3 py-2 text-sm text-text file:mr-3 file:rounded file:border-0 file:bg-brand-50 file:px-3 file:py-1 file:font-semibold file:text-brand-700"
                onChange={(event) => {
                  const selected = event.currentTarget.files?.[0] ?? null;
                  const validationError = profileImageValidationError(selected);
                  if (validationError) {
                    selectFile(null);
                    setImageError(validationError);
                    return;
                  }
                  setImageError("");
                  selectFile(selected);
                }}
                aria-describedby={imageError ? "customer-avatar-error" : undefined}
              />
            </FormField>
            <FormField htmlFor="account-display-name" label="Tên hiển thị">
              <Input
                id="account-display-name"
                required
                maxLength={120}
                value={profile.displayName}
                onChange={(event) => setProfile({ ...profile, displayName: event.target.value })}
              />
            </FormField>
            <FormField htmlFor="account-phone-number" label="Số điện thoại">
              <Input
                id="account-phone-number"
                required
                type="tel"
                value={profile.phoneNumber}
                onChange={(event) => setProfile({ ...profile, phoneNumber: event.target.value })}
              />
            </FormField>
            <FormField htmlFor="account-default-address" label="Địa chỉ mặc định">
              <Input
                id="account-default-address"
                required
                maxLength={500}
                value={profile.defaultAddress}
                onChange={(event) => setProfile({ ...profile, defaultAddress: event.target.value })}
              />
            </FormField>
            {error && <p role="alert" className="text-sm text-danger">{error}</p>}
            <Button type="submit" loading={saving}>
              Lưu hồ sơ
            </Button>
          </form>
        ) : null}
      </main>
        {profile && (
          <aside aria-label="Ảnh đang chọn" className="hidden min-w-0 2xl:col-start-3 2xl:row-start-1 2xl:block 2xl:pt-40">
            <ProfileImagePreview
              label="Ảnh đang chọn"
              imageUrl={previewUrl}
              emptyText="Chưa chọn ảnh"
              imageClassName="aspect-[4/3] w-full rounded-md"
            />
          </aside>
        )}
      </div>
    </div>
  );
}
