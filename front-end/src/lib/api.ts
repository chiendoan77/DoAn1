export type Account = {
  id: string;
  email: string;
  phoneNumber: string;
  username: string;
  fullName: string;
  role: "CUSTOMER" | "PROVIDER" | "ADMIN";
};

export type AdminAccount = Account & {
  status: "ACTIVE" | "SUSPENDED";
  createdAt: string;
};

export type ServiceCategory = {
  id: string;
  name: string;
  description: string;
  icon?: string;
  displayOrder?: number;
  active?: boolean;
};

export type ProviderCategory = {
  id: string;
  status: "PENDING" | "APPROVED" | "REJECTED";
  rejectionReason: string | null;
};

export type CategoryRequest = {
  providerId: string;
  providerName: string;
  identityAccountId: string;
  categoryId: string;
  status: ProviderCategory["status"];
  rejectionReason: string | null;
  requestedAt: string;
};

export type PackageStatus = "DRAFT" | "PENDING_APPROVAL" | "APPROVED" | "REJECTED" | "INACTIVE";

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

export type PageResult<T> = {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
};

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

export type Notification = {
  id: string;
  eventType: string;
  packageId: string | null;
  relatedId: string | null;
  relatedType: "PACKAGE" | "BOOKING" | null;
  message: string;
  createdAt: string;
};

export type Provider = {
  id: string;
  fullName: string;
  categoryIds: string[];
  categories: ProviderCategory[];
  address: string;
  imageUrl: string;
  description: string;
  status: "PENDING" | "APPROVED" | "REJECTED";
  rating: number;
  reviewCount: number;
  demoData: boolean;
  rejectionReason?: string | null;
};

export type OwnProviderProfile = Provider & {
  phoneNumber: string | null;
};

export type AdminProvider = Provider & { suspended: boolean };

export type Booking = {
  id: string;
  categoryId: string;
  categoryName: string;
  packageId: string | null;
  packageName: string | null;
  packagePrice: number | null;
  packageDurationMinutes: number | null;
  providerProfileId: string;
  providerName: string;
  customerName: string;
  scheduledAt: string;
  endAt?: string;
  address: string;
  description: string;
  status: "REQUESTED" | "PENDING_ADMIN_REVIEW" | "ACCEPTED" | "REJECTED" | "COMPLETED" | "CANCELLED";
  cancelReason?: string | null;
  createdAt: string;
};

export type CustomerProfile = {
  displayName: string;
  phoneNumber: string;
  defaultAddress: string;
  updatedAt?: string;
  avatarUrl?: string | null;
};

export type ProfileImageUploadResponse = {
  imageUrl: string;
};

export const MAX_PROFILE_IMAGE_SIZE_BYTES = 5 * 1024 * 1024;

export function profileImageValidationError(file: File | null): string | null {
  if (file && file.size > MAX_PROFILE_IMAGE_SIZE_BYTES) {
    return "Ảnh không được vượt quá 5 MB.";
  }
  return null;
}

export async function uploadProfileImage(path: string, file: File): Promise<ProfileImageUploadResponse> {
  const validationError = profileImageValidationError(file);
  if (validationError) throw new Error(validationError);

  const body = new FormData();
  body.append("file", file);
  return apiRequest<ProfileImageUploadResponse>(path, { method: "POST", body });
}

export type Review = {
  id: string;
  bookingId: string;
  reviewerRole: "CUSTOMER" | "PROVIDER";
  targetRole: "CUSTOMER" | "PROVIDER";
  rating: number;
  comment: string;
  createdAt: string;
  reviewerAccountId?: string;
  targetId?: string;
  hidden?: boolean;
  hiddenReason?: string | null;
  updatedAt?: string;
};

export type Backup = {
  schemaVersion: number;
  backupId: string;
  createdAt: string;
  sha256: string;
  sizeBytes: number;
  databases: string[];
  binlogStartFile: string;
  binlogStartPosition: number;
};

export type BackupBinlog = {
  file: string;
  sizeBytes: number;
  lastModified: string;
};

export type PrimaryRestorePreview = {
  previewId: string;
  backupId: string;
  targetTime: string;
  database: string;
  createdAt: string;
  primaryExists: boolean;
  recoveryExists: boolean;
  tables: Array<{
    tableName: string;
    primaryRows: number;
    recoveryRows: number;
  }>;
  primaryTotalRows: number;
  recoveryTotalRows: number;
};

export type BackupStatus = {
  updatedAt?: string;
  operationId?: string;
  operation?: string;
  operationStatus?: "RUNNING" | "SUCCEEDED" | "FAILED";
  operationPhase?: string;
  operationStartedAt?: string;
  operationCompletedAt?: string;
  operationError?: string | null;
  lastFullBackup?: Backup;
  lastFullBackupError?: string | null;
  lastBinlogArchiveError?: string | null;
  missingBinlogs?: string[];
  lastRestore?: {
    backupId: string;
    targetTime: string;
    recoveryHost: string;
    binlogFilesConsidered: string[];
  };
  lastRestoreError?: string | null;
  lastPrimaryRestore?: {
    database: string;
    backupId: string;
    targetTime: string;
    primaryHost: string;
    restoredTables: number;
    restoredRows: number;
  };
  lastPrimaryRestoreError?: string | null;
};

export type ApiFieldErrors = Record<string, string>;

export class ApiRequestError extends Error {
  constructor(message: string, readonly status: number, readonly fieldErrors: ApiFieldErrors = {}) {
    super(message);
    this.name = "ApiRequestError";
  }
}

function getValidationErrors(payload: unknown): ApiFieldErrors {
  if (!payload || typeof payload !== "object" || !("errors" in payload)) {
    return {};
  }
  const errors = payload.errors;
  if (!errors || typeof errors !== "object") {
    return {};
  }
  return Object.fromEntries(Object.entries(errors).flatMap(([field, value]) => {
    const messages = (Array.isArray(value) ? value : [value])
      .filter((item): item is string => typeof item === "string");
    return messages.length ? [[field, messages.join(" ")]] : [];
  }));
}

function getGatewayErrorMessage(payload: unknown, status: number): string | null {
  if (status < 500 || !payload || typeof payload !== "object" || !("error" in payload)) {
    return null;
  }

  let message: string;
  switch (payload.error) {
    case "Internal Server Error":
      message = "Máy chủ gặp lỗi";
      break;
    case "Bad Gateway":
      message = "Dịch vụ phụ trợ tạm thời không phản hồi";
      break;
    case "Service Unavailable":
      message = "Dịch vụ tạm thời chưa sẵn sàng";
      break;
    default:
      return null;
  }

  const requestId = "requestId" in payload
    && typeof payload.requestId === "string"
    && /^[A-Za-z0-9-]{1,64}$/.test(payload.requestId)
    ? `, mã yêu cầu ${payload.requestId}`
    : "";
  return `${message} (HTTP ${status}${requestId}).`;
}

export async function apiRequest<T>(path: string, init?: RequestInit): Promise<T> {
  const headers = new Headers(init?.headers);
  if (typeof init?.body === "string" && !headers.has("content-type")) {
    headers.set("content-type", "application/json");
  }
  const response = await fetch(`/api/backend/${path.replace(/^\/+/, "")}`, {
    ...init,
    headers,
    cache: "no-store",
  });
  const text = await response.text();
  let payload: unknown;
  if (text) {
    try {
      payload = JSON.parse(text);
    } catch {
      payload = text;
    }
  }

  if (!response.ok) {
    const fieldErrors = getValidationErrors(payload);
    const validationMessages = Object.values(fieldErrors);
    const error = validationMessages.length > 0
      ? validationMessages.join("\n")
      : payload && typeof payload === "object" && "detail" in payload
        ? String(payload.detail)
        : payload && typeof payload === "object" && "message" in payload
          ? String(payload.message)
          : getGatewayErrorMessage(payload, response.status) ?? "Yêu cầu không thành công.";
    throw new ApiRequestError(error, response.status, fieldErrors);
  }
  if (text && typeof payload === "string") {
    throw new Error("Máy chủ trả về dữ liệu không đúng định dạng.");
  }
  return payload as T;
}
