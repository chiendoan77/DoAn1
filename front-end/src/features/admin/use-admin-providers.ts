"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type {
  Account,
  AdminAccount,
  AdminProvider,
  CategoryRequest,
  PageResult,
  Provider,
  ServiceCategory,
} from "@/lib/api";
import { apiRequest } from "@/lib/api";
import { useToast } from "@/shared/ui/toast";
import { errorMessage, requestStatus } from "./admin-request";

const PAGE_SIZE = 20;

export function useAdminProviders() {
  const router = useRouter();
  const toast = useToast();
  const [pendingProviders, setPendingProviders] = useState<Provider[]>([]);
  const [providerPage, setProviderPage] = useState<PageResult<AdminProvider> | null>(null);
  const [eligibleAccounts, setEligibleAccounts] = useState<AdminAccount[]>([]);
  const [categories, setCategories] = useState<ServiceCategory[]>([]);
  const [activeTab, setActiveTab] = useState<"providers" | "category-requests">("providers");
  const [categoryRequests, setCategoryRequests] = useState<PageResult<CategoryRequest> | null>(null);
  const [requestStatusFilter, setRequestStatusFilter] =
    useState<CategoryRequest["status"]>("PENDING");
  const [requestPage, setRequestPage] = useState(0);
  const [requestLoading, setRequestLoading] = useState(false);
  const [approveCategoryRequest, setApproveCategoryRequest] =
    useState<CategoryRequest | null>(null);
  const [rejectCategoryRequest, setRejectCategoryRequest] =
    useState<CategoryRequest | null>(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [approveProvider, setApproveProvider] = useState<Provider | null>(null);
  const [rejectProvider, setRejectProvider] = useState<Provider | null>(null);
  const [suspensionTarget, setSuspensionTarget] = useState<AdminProvider | null>(null);
  const [actionBusy, setActionBusy] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "ADMIN") {
        router.replace("/");
        return;
      }
      const [pending, providers, users, serviceCategories] = await Promise.all([
        apiRequest<Provider[]>("admin/providers/pending"),
        apiRequest<PageResult<AdminProvider>>(`admin/providers?page=${page}&size=${PAGE_SIZE}`),
        fetchAllAccounts(),
        apiRequest<ServiceCategory[]>("catalog/categories"),
      ]);
      setPendingProviders(pending);
      setProviderPage(providers);
      setEligibleAccounts(
        users.filter((user) => user.role === "PROVIDER" && user.status === "ACTIVE"),
      );
      setCategories(serviceCategories);
    } catch (cause) {
      if (requestStatus(cause) === 401) router.replace("/login?next=/admin/providers");
      else
        setError(
          requestStatus(cause) === 403
            ? "Bạn không có quyền quản lý hồ sơ nhà cung cấp."
            : errorMessage(cause, "Không tải được dữ liệu nhà cung cấp."),
        );
    } finally {
      setLoading(false);
    }
  }, [page, router]);

  useEffect(() => {
    void Promise.resolve().then(loadData);
  }, [loadData]);

  const loadCategoryRequests = useCallback(async () => {
    setRequestLoading(true);
    setError("");
    try {
      const result = await apiRequest<PageResult<CategoryRequest>>(
        `admin/providers/category-requests?status=${requestStatusFilter}&page=${requestPage}&size=${PAGE_SIZE}`,
      );
      setCategoryRequests(result);
    } catch (cause) {
      const message =
        requestStatus(cause) === 401
          ? (router.replace("/login?next=/admin/providers"), "Phiên đăng nhập đã hết hạn.")
          : requestStatus(cause) === 403
            ? "Bạn không có quyền duyệt yêu cầu danh mục."
            : errorMessage(cause, "Không tải được yêu cầu danh mục.");
      setError(message);
    } finally {
      setRequestLoading(false);
    }
  }, [requestPage, requestStatusFilter, router]);

  useEffect(() => {
    if (activeTab === "category-requests") void Promise.resolve().then(loadCategoryRequests);
  }, [activeTab, loadCategoryRequests]);

  async function decide(provider: Provider, approved: boolean, reason?: string) {
    setActionBusy(true);
    setError("");
    try {
      await apiRequest<Provider>(`admin/providers/${provider.id}/approval`, {
        method: "PATCH",
        body: JSON.stringify({ approved, reason: reason?.trim() || undefined }),
      });
      toast.success(approved ? "Đã duyệt hồ sơ nhà cung cấp." : "Đã từ chối hồ sơ nhà cung cấp.");
      setApproveProvider(null);
      setRejectProvider(null);
      setPendingProviders((current) => current.filter((item) => item.id !== provider.id));
      if (approved) await loadData();
    } catch (cause) {
      const message =
        requestStatus(cause) === 401
          ? (router.replace("/login?next=/admin/providers"), "Phiên đăng nhập đã hết hạn.")
          : requestStatus(cause) === 403
            ? "Bạn không có quyền duyệt hồ sơ nhà cung cấp."
            : errorMessage(cause, "Không cập nhật được hồ sơ.");
      setError(message);
      toast.error(message);
    } finally {
      setActionBusy(false);
    }
  }

  async function setSuspension() {
    if (!suspensionTarget) return;
    const suspended = !suspensionTarget.suspended;
    setActionBusy(true);
    setError("");
    try {
      await apiRequest<void>(`admin/providers/${suspensionTarget.id}/suspension`, {
        method: "PATCH",
        body: JSON.stringify({ suspended }),
      });
      setProviderPage(
        (current) =>
          current && {
            ...current,
            content: current.content.map((provider) =>
              provider.id === suspensionTarget.id ? { ...provider, suspended } : provider,
            ),
          },
      );
      toast.success(suspended ? "Đã tạm khóa nhà cung cấp." : "Đã mở khóa nhà cung cấp.");
      setSuspensionTarget(null);
    } catch (cause) {
      const message =
        requestStatus(cause) === 401
          ? (router.replace("/login?next=/admin/providers"), "Phiên đăng nhập đã hết hạn.")
          : requestStatus(cause) === 403
            ? "Bạn không có quyền thay đổi trạng thái nhà cung cấp."
            : errorMessage(cause, "Không cập nhật được trạng thái.");
      setError(message);
      toast.error(message);
    } finally {
      setActionBusy(false);
    }
  }

  async function decideCategoryRequest(
    request: CategoryRequest,
    decision: "APPROVE" | "REJECT",
    reason?: string,
  ) {
    setActionBusy(true);
    setError("");
    try {
      await apiRequest(
        `admin/providers/${request.providerId}/categories/${encodeURIComponent(request.categoryId)}/approval`,
        {
          method: "PATCH",
          body: JSON.stringify({
            decision,
            reason: decision === "REJECT" ? reason?.trim() : undefined,
          }),
        },
      );
      toast.success(
        decision === "APPROVE"
          ? "Đã duyệt danh mục nhà cung cấp."
          : "Đã từ chối yêu cầu danh mục.",
      );
      setApproveCategoryRequest(null);
      setRejectCategoryRequest(null);
      await loadCategoryRequests();
    } catch (cause) {
      const message =
        requestStatus(cause) === 401
          ? (router.replace("/login?next=/admin/providers"), "Phiên đăng nhập đã hết hạn.")
          : requestStatus(cause) === 403
            ? "Bạn không có quyền duyệt yêu cầu danh mục."
            : errorMessage(cause, "Không cập nhật được yêu cầu danh mục.");
      setError(message);
      toast.error(message);
    } finally {
      setActionBusy(false);
    }
  }

  function handleCreated() {
    toast.success("Đã tạo hồ sơ nhà cung cấp ở trạng thái đã duyệt.");
    void loadData();
  }

  return {
    pendingProviders,
    providerPage,
    eligibleAccounts,
    categories,
    activeTab,
    setActiveTab,
    categoryRequests,
    requestStatusFilter,
    setRequestStatusFilter,
    requestPage,
    setRequestPage,
    requestLoading,
    approveCategoryRequest,
    rejectCategoryRequest,
    setApproveCategoryRequest,
    setRejectCategoryRequest,
    page,
    setPage,
    loading,
    error,
    setError,
    approveProvider,
    rejectProvider,
    suspensionTarget,
    actionBusy,
    setApproveProvider,
    setRejectProvider,
    setSuspensionTarget,
    decide,
    setSuspension,
    decideCategoryRequest,
    handleCreated,
    redirectToLogin: () => router.replace("/login?next=/admin/providers"),
  };
}

async function fetchAllAccounts(): Promise<AdminAccount[]> {
  const accounts: AdminAccount[] = [];
  for (let page = 0; ; page += 1) {
    const result = await apiRequest<PageResult<AdminAccount>>(`admin/users?page=${page}&size=100`);
    accounts.push(...result.content);
    if (result.content.length === 0 || page + 1 >= result.totalPages) return accounts;
  }
}
