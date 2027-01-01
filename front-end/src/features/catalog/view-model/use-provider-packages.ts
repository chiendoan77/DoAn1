import { FormEvent, useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { ApiRequestError } from "@/lib/client/api";
import type { OwnProviderProfile } from "@/shared/model/profile-types";
import type {
  ServiceCategory,
  ServicePackage,
} from "@/shared/model/catalog-types";
import { useToast } from "@/shared/ui/toast";
import { getCurrentAccount } from "@/shared/model/session";
import { getProviderProfile } from "@/shared/model/profiles";
import { getCategories } from "@/shared/model/categories";
import {
  type PackageForm,
  listMyPackages,
  savePackage,
  submitPackage,
  archivePackageRequest,
} from "../model/provider-packages";

const emptyForm: PackageForm = {
  categoryId: "",
  name: "",
  description: "",
  price: "",
  durationMinutes: "",
};

export function useProviderPackagesViewModel() {
  const router = useRouter();
  const toast = useToast();
  const [catalogCategories, setCatalogCategories] = useState<ServiceCategory[]>([]);
  const [packages, setPackages] = useState<ServicePackage[]>([]);
  const [providerProfile, setProviderProfile] =
    useState<OwnProviderProfile | null>(null);
  const [accountPhone, setAccountPhone] = useState("");
  const [editing, setEditing] = useState<ServicePackage | null>(null);
  const [fields, setFields] = useState<PackageForm>(emptyForm);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [archivePackage, setArchivePackage] = useState<ServicePackage | null>(
    null,
  );
  const [archiving, setArchiving] = useState(false);

  const load = useCallback(async () => {
    setError("");
    try {
      const account = await getCurrentAccount();
      if (account.role !== "PROVIDER") {
        router.replace(
          account.role === "CUSTOMER" ? "/account" : "/admin/providers",
        );
        return;
      }
      setAccountPhone(account.phoneNumber);
      const [categoryList, result, profile] = await Promise.all([
        getCategories(),
        listMyPackages(),
        getProviderProfile().catch((cause) => {
          if (cause instanceof ApiRequestError && cause.status === 404) {
            return null;
          }
          throw cause;
        }),
      ]);
      setCatalogCategories(categoryList);
      setPackages(result.content);
      setProviderProfile(profile);
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "Không tải được gói dịch vụ.",
      );
      if (cause instanceof ApiRequestError && cause.status === 401) {
        router.replace("/login?next=/provider-dashboard/packages");
      }
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    void Promise.resolve().then(load);
  }, [load]);

  const providerPhone =
    providerProfile?.phoneNumber?.trim() || accountPhone.trim();

  const requiresApproval = !editing || editing.status === "APPROVED";
  const categories = catalogCategories.filter(
    (category) =>
      category.active !== false &&
      (!requiresApproval ||
        providerProfile?.categories.some(
          (item) => item.id === category.id && item.status === "APPROVED",
        )),
  );
  // Only a new draft may default to the first option. Never silently recategorize an edit.
  const selectedCategory =
    editing || fields.categoryId
      ? categories.find((category) => category.id === fields.categoryId)
      : categories[0];
  const form = { ...fields, categoryId: selectedCategory?.id ?? "" };

  function updateField(field: keyof PackageForm, value: string) {
    setFields((current) => ({ ...current, [field]: value }));
  }

  function startEdit(servicePackage: ServicePackage) {
    setEditing(servicePackage);
    setFields({
      categoryId: servicePackage.categoryId,
      name: servicePackage.name,
      description: servicePackage.description,
      price: String(servicePackage.price),
      durationMinutes: String(servicePackage.durationMinutes),
    });
  }

  function resetForm() {
    setEditing(null);
    setFields(emptyForm);
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    if (!providerProfile || !providerPhone) {
      setError(
        "Không tìm thấy số điện thoại trong hồ sơ hoặc tài khoản nhà cung cấp.",
      );
      return;
    }
    if (requiresApproval && providerProfile.status !== "APPROVED") {
      setError(
        "Hồ sơ nhà cung cấp cần được Admin duyệt trước khi tạo hoặc cập nhật gói.",
      );
      return;
    }
    if (!form.categoryId) {
      setError("Vui lòng chọn danh mục khả dụng cho gói dịch vụ.");
      return;
    }
    setSaving(true);
    try {
      await savePackage(form, providerPhone, editing);
      resetForm();
      await load();
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "Không lưu được gói dịch vụ.",
      );
    } finally {
      setSaving(false);
    }
  }

  async function submitForApproval(servicePackage: ServicePackage) {
    setError("");
    try {
      await submitPackage(servicePackage);
      toast.success("Đã gửi gói để Admin duyệt.");
      await load();
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không gửi duyệt được gói dịch vụ.",
      );
    }
  }

  async function archive(servicePackage: ServicePackage) {
    setArchiving(true);
    setError("");
    try {
      await archivePackageRequest(servicePackage);
      if (editing?.id === servicePackage.id) resetForm();
      setPackages((current) =>
        current.filter((item) => item.id !== servicePackage.id),
      );
      toast.success("Đã lưu trữ gói dịch vụ.");
      setArchivePackage(null);
      await load();
    } catch (cause) {
      setArchivePackage(null);
      setError(
        cause instanceof Error
          ? cause.message
          : "Không lưu trữ được gói dịch vụ.",
      );
    } finally {
      setArchiving(false);
    }
  }

  return {
    categories,
    packages,
    providerProfile,
    requiresApproval,
    editing,
    form,
    updateField,
    loading,
    saving,
    error,
    archivePackage,
    setArchivePackage,
    archiving,
    providerPhone,
    startEdit,
    resetForm,
    save,
    submitForApproval,
    archive,
  };
}
