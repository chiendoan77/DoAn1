import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type { Account } from "@/shared/model/account-types";
import type { CustomerProfile } from "@/shared/model/profile-types";
import { profileImageValidationError } from "@/lib/client/api";
import { useToast } from "@/shared/ui/toast";
import { useProfileImageFile } from "@/shared/hooks/use-profile-image-file";
import { getCurrentAccount } from "@/shared/model/session";
import { getCustomerProfile } from "@/shared/model/profiles";
import { uploadAvatar, updateProfile } from "../model/account-profile";

export function useAccountProfileViewModel() {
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
      const current = await getCurrentAccount();
      if (current.role !== "CUSTOMER") {
        router.replace(
          current.role === "PROVIDER"
            ? "/provider-dashboard/profile"
            : "/admin/providers",
        );
        return;
      }
      setAccount(current);
      try {
        setProfile(await getCustomerProfile());
      } catch (cause) {
        if (
          cause instanceof Error &&
          cause.message.includes("Hồ sơ khách hàng")
        ) {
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
      setError(
        cause instanceof Error
          ? cause.message
          : "Không tải được hồ sơ cá nhân.",
      );
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    void Promise.resolve().then(loadProfile);
  }, [loadProfile]);

  function handleImageChange(selected: File | null) {
    const validationError = profileImageValidationError(selected);
    if (validationError) {
      selectFile(null);
      setImageError(validationError);
      return;
    }
    setImageError("");
    selectFile(selected);
  }

  async function saveProfile(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!profile) return;
    setSaving(true);
    setError("");
    try {
      let avatarUrl = profile.avatarUrl ?? null;
      if (imageFile) {
        avatarUrl = (await uploadAvatar(imageFile)).imageUrl;
      }
      const updatedProfile = await updateProfile(profile, avatarUrl);
      setProfile(updatedProfile);
      selectFile(null);
      setImageError("");
      toast.success("Đã lưu hồ sơ khách hàng.");
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không cập nhật được hồ sơ cá nhân.",
      );
    } finally {
      setSaving(false);
    }
  }

  return {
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
  };
}
