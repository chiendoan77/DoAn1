import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type { AdminAccount } from "@/features/admin/model/admin-types";
import type { PageResult } from "@/shared/model/api-types";
import { useToast } from "@/shared/ui/toast";
import { matchesAdminSearch } from "@/shared/utils/admin-search";
import { getCurrentAccount } from "@/shared/model/session";
import { listAccounts, updateAccountStatus } from "../model/accounts";

const PAGE_SIZE = 20;

export function useAdminAccountsViewModel() {
  const router = useRouter();
  const toast = useToast();
  const [result, setResult] = useState<PageResult<AdminAccount> | null>(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [target, setTarget] = useState<AdminAccount | null>(null);
  const [search, setSearch] = useState("");

  const loadAccounts = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await getCurrentAccount();
      if (account.role !== "ADMIN") {
        router.replace("/login?next=/admin/accounts");
        return;
      }
      setResult(await listAccounts(page, PAGE_SIZE));
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không tải được danh sách tài khoản.",
      );
    } finally {
      setLoading(false);
    }
  }, [page, router]);

  useEffect(() => {
    void Promise.resolve().then(loadAccounts);
  }, [loadAccounts]);

  const filteredAccounts = (result?.content ?? []).filter((item) =>
    matchesAdminSearch(
      search,
      item.fullName,
      item.email,
      item.phoneNumber,
      item.username,
      item.role,
      item.status,
      item.id,
    ),
  );

  async function changeStatus(reason?: string) {
    if (!target || !reason) return;
    setBusy(true);
    try {
      const status = target.status === "ACTIVE" ? "SUSPENDED" : "ACTIVE";
      await updateAccountStatus(target, status, reason);
      toast.success(
        status === "SUSPENDED"
          ? "Đã tạm khóa tài khoản."
          : "Đã kích hoạt tài khoản.",
      );
      setTarget(null);
      await loadAccounts();
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không cập nhật được trạng thái tài khoản.",
      );
    } finally {
      setBusy(false);
    }
  }

  return {
    result,
    page,
    setPage,
    loading,
    busy,
    error,
    target,
    setTarget,
    search,
    setSearch,
    filteredAccounts,
    changeStatus,
  };
}
