export type ServiceCategory = {
  id: string;
  name: string;
  description: string;
  icon?: string;
  displayOrder?: number;
  active?: boolean;
};

export type PackageStatus =
  "DRAFT" | "PENDING_APPROVAL" | "APPROVED" | "REJECTED" | "INACTIVE";

export type ServicePackage = {
  id: string;
  providerId: string;
  categoryId: string;
  name: string;
  description: string;
  price: number;
  durationMinutes: number;
  providerPhone: string;
  status: PackageStatus;
  rejectionReason: string | null;
  version: number;
  createdAt: string;
  updatedAt: string;
};
