"use client";

import { ArrowLeft, Phone, MapPin, UserRound } from "lucide-react";
import Link from "next/link";
import { SiteHeader } from "@/shared/layout/site-header";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { ProfileImagePreview } from "@/shared/components/profile-image-comparison";
import { Skeleton } from "@/shared/ui/skeleton";
import { useAccountProfileViewModel } from "../view-model/use-account-profile";

export function AccountProfilePage() {
  const {
    account,
    profile,
    setProfile,
    loading,
    saving,
    error,
    imageError,
    previewUrl,
    loadProfile,
    handleImageChange,
    saveProfile,
  } = useAccountProfileViewModel();

  return (
    <div className="min-h-screen bg-bg">
      <SiteHeader />
      <main id="main-content" className="mx-auto max-w-3xl px-4 py-8">
        <Link
          id="content-start"
          href="/history"
          className="action secondary scroll-mt-28"
        >
          <ArrowLeft aria-hidden />
          Quay lại lịch sử hoạt động
        </Link>
        <p className="mt-6 text-sm font-bold text-brand-700">Tài khoản</p>
        <h1 className="mt-2 text-3xl font-bold text-text">Hồ sơ cá nhân</h1>
        <p className="mt-2 text-sm leading-6 text-muted">
          Cập nhật thông tin liên hệ và địa chỉ mặc định dùng khi đặt dịch vụ.
        </p>

        {loading ? (
          <div
            className="mt-8 space-y-4"
            role="status"
            aria-busy="true"
            aria-label="Đang tải hồ sơ"
          >
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
          </div>
        ) : error && !profile ? (
          <div className="mt-8 rounded-md border border-danger/30 bg-danger-bg p-5">
            <p role="alert" className="text-sm text-danger">
              {error}
            </p>
            <Button
              type="button"
              className="mt-4"
              onClick={() => void loadProfile()}
            >
              Thử lại
            </Button>
          </div>
        ) : profile ? (
          <>
            <div className="mt-6 flex flex-wrap items-center gap-4">
              <aside aria-label="Ảnh hồ sơ hiện tại" className="profile-avatar">
                <ProfileImagePreview
                  label="Ảnh có sẵn"
                  imageUrl={profile.avatarUrl}
                  emptyText="Chưa có ảnh"
                  imageClassName="avatar size-20"
                />
              </aside>
              <h2 className="min-w-0 flex-1 break-words text-xl font-bold">
                {profile.displayName || account?.fullName}
              </h2>
              <aside
                aria-label="Ảnh đang chọn"
                className={previewUrl ? "profile-avatar" : "sr-only"}
              >
                <ProfileImagePreview
                  label="Ảnh đang chọn"
                  imageUrl={previewUrl}
                  emptyText="Chưa chọn ảnh"
                  imageClassName="avatar size-20"
                />
              </aside>
            </div>
            <form
              onSubmit={saveProfile}
              className="mt-6 space-y-6 shadow-md rounded-lg border border-border bg-surface p-5 sm:p-7"
            >
              <p className="text-sm text-muted">
                Email tài khoản:{" "}
                <strong className="text-text">{account?.email}</strong>
              </p>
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
                  onChange={(event) =>
                    handleImageChange(event.currentTarget.files?.[0] ?? null)
                  }
                  aria-describedby={
                    imageError ? "customer-avatar-error" : undefined
                  }
                />
              </FormField>
              <FormField htmlFor="account-display-name" label="Tên hiển thị">
                <Input
                  icon={<UserRound />}
                  id="account-display-name"
                  required
                  maxLength={120}
                  value={profile.displayName}
                  onChange={(event) =>
                    setProfile({ ...profile, displayName: event.target.value })
                  }
                />
              </FormField>
              <FormField htmlFor="account-phone-number" label="Số điện thoại">
                <Input
                  icon={<Phone />}
                  id="account-phone-number"
                  required
                  type="tel"
                  value={profile.phoneNumber}
                  onChange={(event) =>
                    setProfile({ ...profile, phoneNumber: event.target.value })
                  }
                />
              </FormField>
              <FormField
                htmlFor="account-default-address"
                label="Địa chỉ mặc định"
              >
                <Input
                  icon={<MapPin />}
                  id="account-default-address"
                  required
                  maxLength={500}
                  value={profile.defaultAddress}
                  onChange={(event) =>
                    setProfile({
                      ...profile,
                      defaultAddress: event.target.value,
                    })
                  }
                />
              </FormField>
              {error && (
                <p role="alert" className="text-sm text-danger">
                  {error}
                </p>
              )}
              <Button type="submit" loading={saving}>
                Lưu hồ sơ
              </Button>
            </form>
          </>
        ) : null}
      </main>
    </div>
  );
}
