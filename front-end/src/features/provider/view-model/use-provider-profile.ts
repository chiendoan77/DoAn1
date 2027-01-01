import { useCallback, useEffect, useState } from "react";
import type { FormEvent } from "react";
import { useRouter } from "next/navigation";
import { ApiRequestError, profileImageValidationError } from "@/lib/client/api";
import type { OwnProviderProfile } from "@/shared/model/profile-types";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import { useToast } from "@/shared/ui/toast";
import { useProfileImageFile } from "@/shared/hooks/use-profile-image-file";
import type { ProfileFormData } from "../model/provider-profile-types";
import { getCurrentAccount } from "@/shared/model/session";
import {
  getProviderProfile,
  uploadProviderImage,
} from "@/shared/model/profiles";
import { getCategories } from "@/shared/model/categories";
import {
  requestCategories,
  removeCategory,
  updateProfile,
  submitApplication,
} from "../model/provider-profile";

const emptyFormData: ProfileFormData = {
  fullName: "",
  phoneNumber: "",
  categoryIds: [],
  address: "",
  imageUrl: "",
  description: "",
};

export function useProviderProfile() {
  const router = useRouter();
  const toast = useToast();
  const [profile, setProfile] = useState<OwnProviderProfile | null>(null);
  const [categories, setCategories] = useState<ServiceCategory[]>([]);
  const [form, setForm] = useState<ProfileFormData>(emptyFormData);
  const [additionalCategoryIds, setAdditionalCategoryIds] = useState<string[]>(
    [],
  );
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [categoryActionLoading, setCategoryActionLoading] = useState(false);
  const [error, setError] = useState("");
  const [imageError, setImageError] = useState("");
  const [showConfirm, setShowConfirm] = useState(false);
  const [confirmError, setConfirmError] = useState("");
  const { file: imageFile, previewUrl, selectFile } = useProfileImageFile();

  const loadData = useCallback(async () => {
    setError("");
    try {
      const account = await getCurrentAccount();
      if (account.role !== "PROVIDER") {
        router.replace(
          account.role === "CUSTOMER" ? "/account" : "/admin/providers",
        );
        return;
      }
      const [catList, profileRes] = await Promise.all([
        getCategories(),
        getProviderProfile().catch((cause) => {
          if (cause instanceof ApiRequestError && cause.status === 404) {
            return null;
          }
          throw cause;
        }),
      ]);
      setCategories(catList);
      setProfile(profileRes);
      if (profileRes) {
        setForm({
          fullName: profileRes.fullName,
          phoneNumber:
            profileRes.phoneNumber?.trim() || account.phoneNumber.trim(),
          categoryIds: profileRes.categoryIds || [],
          address: profileRes.address || "",
          imageUrl: profileRes.imageUrl || "",
          description: profileRes.description || "",
        });
      } else {
        setForm({
          ...emptyFormData,
          fullName: account.fullName,
          phoneNumber: account.phoneNumber,
          categoryIds: catList.length > 0 ? [catList[0].id] : [],
        });
      }
    } catch (cause) {
      if (cause instanceof ApiRequestError && cause.status === 401) {
        router.replace("/login?next=/provider-dashboard/profile");
        return;
      }
      setError(
        cause instanceof Error
          ? cause.message
          : "Không tải được hồ sơ nhà cung cấp.",
      );
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    void Promise.resolve().then(loadData);
  }, [loadData]);

  function toggleCategory(categoryId: string) {
    setForm((previous) => {
      const exists = previous.categoryIds.includes(categoryId);
      const updated = exists
        ? previous.categoryIds.filter((id) => id !== categoryId)
        : [...previous.categoryIds, categoryId];
      return { ...previous, categoryIds: updated };
    });
  }

  function toggleAdditionalCategory(categoryId: string) {
    setError("");
    setAdditionalCategoryIds((current) =>
      current.includes(categoryId)
        ? current.filter((id) => id !== categoryId)
        : [...current, categoryId],
    );
  }

  async function registerAdditionalCategories() {
    if (additionalCategoryIds.length === 0) {
      setError("Vui lòng chọn ít nhất một danh mục để đăng ký.");
      return;
    }
    setCategoryActionLoading(true);
    setError("");
    try {
      const updated = await requestCategories(additionalCategoryIds);
      setProfile(updated);
      setAdditionalCategoryIds([]);
      toast.success("Đã gửi yêu cầu đăng ký danh mục mới để Admin duyệt.");
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "Không đăng ký được danh mục.",
      );
    } finally {
      setCategoryActionLoading(false);
    }
  }

  async function withdrawCategory(categoryId: string) {
    setCategoryActionLoading(true);
    setError("");
    try {
      await removeCategory(categoryId);
      const updated = await getProviderProfile();
      setProfile(updated);
      setForm((current) => ({ ...current, categoryIds: updated.categoryIds }));
      toast.success("Đã rút yêu cầu đăng ký danh mục.");
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không rút được yêu cầu danh mục.",
      );
    } finally {
      setCategoryActionLoading(false);
    }
  }

  function handleImageChange(file: File | null) {
    const validationError = profileImageValidationError(file);
    if (validationError) {
      selectFile(null);
      setImageError(validationError);
      return;
    }
    setImageError("");
    selectFile(file);
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!form.fullName.trim()) {
      setError("Vui lòng nhập tên nhà cung cấp.");
      return;
    }
    if (!form.phoneNumber.trim()) {
      setError("Vui lòng nhập số điện thoại liên hệ.");
      return;
    }
    if (form.categoryIds.length === 0) {
      setError("Vui lòng chọn ít nhất một danh mục dịch vụ.");
      return;
    }
    if (!form.address.trim()) {
      setError("Vui lòng nhập địa chỉ hoạt động.");
      return;
    }
    if (!form.imageUrl.trim() && !imageFile) {
      setImageError("Vui lòng chọn ảnh đại diện hoặc cơ sở.");
      return;
    }
    if (!form.description.trim()) {
      setError("Vui lòng nhập mô tả giới thiệu dịch vụ.");
      return;
    }

    if (profile && profile.status === "APPROVED") {
      setConfirmError("");
      setShowConfirm(true);
    } else {
      void saveProfile();
    }
  }

  async function saveProfile(inConfirmationDialog = false) {
    setSaving(true);
    setError("");
    setConfirmError("");
    setImageError("");
    try {
      const imageUrl = imageFile
        ? (await uploadProviderImage(imageFile)).imageUrl
        : form.imageUrl;
      const formData = { ...form, imageUrl };
      let updated: OwnProviderProfile;
      if (profile) {
        updated = await updateProfile(formData);
        toast.success(
          "Đã cập nhật hồ sơ. Hồ sơ đã được chuyển về trạng thái chờ duyệt (PENDING).",
        );
      } else {
        updated = await submitApplication(formData);
        toast.success("Đã gửi hồ sơ đăng ký nhà cung cấp thành công.");
      }
      setProfile(updated);
      setForm((current) => ({ ...current, imageUrl: updated.imageUrl }));
      selectFile(null);
      setShowConfirm(false);
      setConfirmError("");
    } catch (cause) {
      const message =
        cause instanceof Error ? cause.message : "Không lưu được hồ sơ.";
      if (inConfirmationDialog) setConfirmError(message);
      else setError(message);
    } finally {
      setSaving(false);
    }
  }

  const selectedCategoryNames = categories
    .filter((category) => form.categoryIds.includes(category.id))
    .map((category) => category.name);
  const additionalCategories = categories.filter((category) => {
    const status = profile?.categories.find(
      (item) => item.id === category.id,
    )?.status;
    return status !== "APPROVED" && status !== "PENDING";
  });

  return {
    selectedCategoryNames,
    additionalCategories,
    profile,
    categories,
    form,
    setForm,
    additionalCategoryIds,
    loading,
    saving,
    categoryActionLoading,
    error,
    imageError,
    showConfirm,
    setShowConfirm,
    confirmError,
    setConfirmError,
    imageFile,
    previewUrl,
    goBack: () => router.back(),
    handleSubmit,
    saveProfile,
    handleImageChange,
    toggleCategory,
    toggleAdditionalCategory,
    registerAdditionalCategories,
    withdrawCategory,
  };
}
