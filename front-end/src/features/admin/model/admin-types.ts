import type { Account } from "@/shared/model/account-types";
import type { Provider, ProviderCategory } from "@/shared/model/profile-types";

export type AdminAccount = Account & {
  status: "ACTIVE" | "SUSPENDED";
  createdAt: string;
};

export type AdminProvider = Provider & { suspended: boolean };

export type CategoryRequest = {
  providerId: string;
  providerName: string;
  identityAccountId: string;
  categoryId: string;
  status: ProviderCategory["status"];
  rejectionReason: string | null;
  requestedAt: string;
};
