export type PackageApproval = {
  id: string;
  packageId: string;
  actorId: string;
  adminId: string | null;
  action: string;
  reason: string | null;
  packageVersion: number;
  createdAt: string;
};
