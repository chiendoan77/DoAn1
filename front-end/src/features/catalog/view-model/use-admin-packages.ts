import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type { PackageApproval } from "@/features/catalog/model/package-approval";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { useToast } from "@/shared/ui/toast";
import { matchesAdminSearch } from "@/shared/utils/admin-search";
import { getCurrentAccount } from "@/shared/model/session";
import {
  listPackages,
  approvePackageRequest,
  rejectPackageRequest,
  deactivatePackageRequest,
  getPackageHistory,
} from "../model/admin-packages";

export const statusLabels: Record<ServicePackage["status"], string> = {
  DRAFT: "Bản nháp",
  PENDING_APPROVAL: "Đang chờ duyệt",
  APPROVED: "Đã duyệt",
  REJECTED: "Bị từ chối",
  INACTIVE: "Đã ngừng hoạt động",
};

export function useAdminPackagesViewModel() {
  const router = useRouter();
  const toast = useToast();
  const [packages, setPackages] = useState<ServicePackage[]>([]);
  const [allPackages, setAllPackages] = useState(false);
  const [history, setHistory] = useState<Record<string, PackageApproval[]>>({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [approvePackage, setApprovePackage] = useState<ServicePackage | null>(
    null,
  );
  const [rejectPackage, setRejectPackage] = useState<ServicePackage | null>(
    null,
  );
  const [deactivatePackage, setDeactivatePackage] =
    useState<ServicePackage | null>(null);
  const [actionBusy, setActionBusy] = useState(false);
  const [search, setSearch] = useState("");

  const load = useCallback(async () => {
    setError("");
    try {
      const account = await getCurrentAccount();
      if (account.role !== "ADMIN") {
        router.replace("/login?next=/admin/packages");
        return;
      }
      const result = await listPackages(allPackages);
      setPackages(result.content);
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "Không tải được gói dịch vụ.",
      );
    } finally {
      setLoading(false);
    }
  }, [allPackages, router]);

  useEffect(() => {
    void Promise.resolve().then(load);
  }, [load]);

  const filteredPackages = packages.filter((servicePackage) =>
    matchesAdminSearch(
      search,
      servicePackage.id,
      servicePackage.name,
      servicePackage.description,
      servicePackage.providerPhone,
      servicePackage.price,
      servicePackage.durationMinutes,
      statusLabels[servicePackage.status],
    ),
  );

  async function approve(servicePackage: ServicePackage) {
    setActionBusy(true);
    setError("");
    try {
      await approvePackageRequest(servicePackage);
      toast.success("Đã duyệt gói dịch vụ.");
      setApprovePackage(null);
      await load();
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không duyệt được gói dịch vụ.",
      );
    } finally {
      setActionBusy(false);
    }
  }

  async function reject(
    servicePackage: ServicePackage,
    suppliedReason?: string,
  ) {
    const reason = suppliedReason?.trim();
    if (!reason) {
      setError("Vui lòng nhập lý do từ chối.");
      return;
    }
    setActionBusy(true);
    setError("");
    try {
      await rejectPackageRequest(servicePackage, reason);
      toast.success("Đã từ chối gói dịch vụ.");
      setRejectPackage(null);
      await load();
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không từ chối được gói dịch vụ.",
      );
    } finally {
      setActionBusy(false);
    }
  }

  async function deactivate(servicePackage: ServicePackage) {
    setActionBusy(true);
    setError("");
    try {
      await deactivatePackageRequest(servicePackage);
      toast.success("Đã ngừng hoạt động gói.");
      setDeactivatePackage(null);
      await load();
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không ngừng hoạt động được gói dịch vụ.",
      );
    } finally {
      setActionBusy(false);
    }
  }

  const historyLookupId =
    !loading &&
    filteredPackages.length === 0 &&
    /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(search.trim())
      ? search.trim().toLowerCase()
      : null;

  async function showHistory(packageId: string) {
    setError("");
    try {
      const items = await getPackageHistory(packageId);
      setHistory((current) => ({ ...current, [packageId]: items }));
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không tải được lịch sử kiểm duyệt.",
      );
    }
  }

  return {
    packages,
    allPackages,
    setAllPackages,
    history,
    loading,
    error,
    approvePackage,
    setApprovePackage,
    rejectPackage,
    setRejectPackage,
    deactivatePackage,
    setDeactivatePackage,
    actionBusy,
    search,
    setSearch,
    filteredPackages,
    historyLookupId,
    approve,
    reject,
    deactivate,
    showHistory,
  };
}
