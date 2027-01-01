"use client";

import type { Dispatch, SetStateAction } from "react";
import type {
  CategoryRequest,
  AdminProvider,
} from "@/features/admin/model/admin-types";
import type { Provider } from "@/shared/model/profile-types";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";

type Props = {
  approveProvider: Provider | null;
  rejectProvider: Provider | null;
  suspensionTarget: AdminProvider | null;
  approveCategoryRequest: CategoryRequest | null;
  rejectCategoryRequest: CategoryRequest | null;
  actionBusy: boolean;
  setApproveProvider: Dispatch<SetStateAction<Provider | null>>;
  setRejectProvider: Dispatch<SetStateAction<Provider | null>>;
  setSuspensionTarget: Dispatch<SetStateAction<AdminProvider | null>>;
  setApproveCategoryRequest: Dispatch<SetStateAction<CategoryRequest | null>>;
  setRejectCategoryRequest: Dispatch<SetStateAction<CategoryRequest | null>>;
  decideProvider: (
    provider: Provider,
    approved: boolean,
    reason?: string,
  ) => void;
  decideCategoryRequest: (
    request: CategoryRequest,
    decision: "APPROVE" | "REJECT",
    reason?: string,
  ) => void;
  setSuspension: () => void;
};

export function AdminProviderDialogs({
  approveProvider,
  rejectProvider,
  suspensionTarget,
  approveCategoryRequest,
  rejectCategoryRequest,
  actionBusy,
  setApproveProvider,
  setRejectProvider,
  setSuspensionTarget,
  setApproveCategoryRequest,
  setRejectCategoryRequest,
  decideProvider,
  decideCategoryRequest,
  setSuspension,
}: Props) {
  return (
    <>
      <ConfirmDialog
        open={approveProvider !== null}
        title={
          approveProvider
            ? `Duyệt hồ sơ “${approveProvider.fullName}”?`
            : "Duyệt hồ sơ?"
        }
        description="Hồ sơ sẽ xuất hiện công khai trong danh mục nhà cung cấp."
        confirmLabel="Duyệt hồ sơ"
        loading={actionBusy}
        onCancel={() => setApproveProvider(null)}
        onConfirm={() =>
          approveProvider
            ? void decideProvider(approveProvider, true)
            : undefined
        }
      />
      <ConfirmDialog
        open={approveCategoryRequest !== null}
        title={
          approveCategoryRequest
            ? `Duyệt ${approveCategoryRequest.categoryId} cho ${approveCategoryRequest.providerName}?`
            : "Duyệt yêu cầu danh mục?"
        }
        description="Danh mục này sẽ được hiển thị công khai cho nhà cung cấp."
        confirmLabel="Duyệt danh mục"
        loading={actionBusy}
        onCancel={() => setApproveCategoryRequest(null)}
        onConfirm={() =>
          approveCategoryRequest
            ? void decideCategoryRequest(approveCategoryRequest, "APPROVE")
            : undefined
        }
      />
      <ConfirmDialog
        open={rejectCategoryRequest !== null}
        title={
          rejectCategoryRequest
            ? `Từ chối ${rejectCategoryRequest.categoryId} cho ${rejectCategoryRequest.providerName}?`
            : "Từ chối yêu cầu danh mục?"
        }
        description="Nhà cung cấp sẽ nhận thông báo kèm lý do từ chối."
        confirmLabel="Từ chối danh mục"
        requireReason
        minReasonLength={1}
        loading={actionBusy}
        onCancel={() => setRejectCategoryRequest(null)}
        onConfirm={(reason) =>
          rejectCategoryRequest
            ? void decideCategoryRequest(
                rejectCategoryRequest,
                "REJECT",
                reason,
              )
            : undefined
        }
      />
      <ConfirmDialog
        open={rejectProvider !== null}
        title={
          rejectProvider
            ? `Từ chối hồ sơ “${rejectProvider.fullName}”?`
            : "Từ chối hồ sơ?"
        }
        description="Nhà cung cấp sẽ nhận thông báo và không xuất hiện trong danh sách công khai."
        confirmLabel="Từ chối hồ sơ"
        requireReason
        loading={actionBusy}
        onCancel={() => setRejectProvider(null)}
        onConfirm={(reason) =>
          rejectProvider
            ? void decideProvider(rejectProvider, false, reason)
            : undefined
        }
      />
      <ConfirmDialog
        open={suspensionTarget !== null}
        title={
          suspensionTarget?.suspended
            ? `Mở khóa ${suspensionTarget.fullName}?`
            : `Tạm khóa ${suspensionTarget?.fullName}?`
        }
        description={
          suspensionTarget?.suspended
            ? "Nhà cung cấp sẽ hoạt động công khai trở lại nếu hồ sơ đã được duyệt."
            : "Nhà cung cấp sẽ tạm ngừng xuất hiện trong kết quả dịch vụ công khai."
        }
        confirmLabel={
          suspensionTarget?.suspended
            ? "Mở khóa nhà cung cấp"
            : "Tạm khóa nhà cung cấp"
        }
        loading={actionBusy}
        onCancel={() => setSuspensionTarget(null)}
        onConfirm={() => void setSuspension()}
      />
    </>
  );
}
