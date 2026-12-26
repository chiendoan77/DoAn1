import type { ApiFieldErrors } from "@/shared/model/api-types";
import type { ProfileImageUploadResponse } from "@/shared/model/profile-types";

export const MAX_PROFILE_IMAGE_SIZE_BYTES = 5 * 1024 * 1024;

export function profileImageValidationError(file: File | null): string | null {
  if (file && file.size > MAX_PROFILE_IMAGE_SIZE_BYTES) {
    return "Ảnh không được vượt quá 5 MB.";
  }
  return null;
}

export async function uploadProfileImage(
  path: string,
  file: File,
): Promise<ProfileImageUploadResponse> {
  const validationError = profileImageValidationError(file);
  if (validationError) throw new Error(validationError);

  const body = new FormData();
  body.append("file", file);
  return apiRequest<ProfileImageUploadResponse>(path, { method: "POST", body });
}

export class ApiRequestError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly fieldErrors: ApiFieldErrors = {},
  ) {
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
  return Object.fromEntries(
    Object.entries(errors).flatMap(([field, value]) => {
      const messages = (Array.isArray(value) ? value : [value]).filter(
        (item): item is string => typeof item === "string",
      );
      return messages.length ? [[field, messages.join(" ")]] : [];
    }),
  );
}

function getGatewayErrorMessage(
  payload: unknown,
  status: number,
): string | null {
  if (
    status < 500 ||
    !payload ||
    typeof payload !== "object" ||
    !("error" in payload)
  ) {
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

  const requestId =
    "requestId" in payload &&
    typeof payload.requestId === "string" &&
    /^[A-Za-z0-9-]{1,64}$/.test(payload.requestId)
      ? `, mã yêu cầu ${payload.requestId}`
      : "";
  return `${message} (HTTP ${status}${requestId}).`;
}

export async function apiRequest<T>(
  path: string,
  init?: RequestInit,
): Promise<T> {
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
    const error =
      validationMessages.length > 0
        ? validationMessages.join("\n")
        : payload && typeof payload === "object" && "detail" in payload
          ? String(payload.detail)
          : payload && typeof payload === "object" && "message" in payload
            ? String(payload.message)
            : (getGatewayErrorMessage(payload, response.status) ??
              "Yêu cầu không thành công.");
    throw new ApiRequestError(error, response.status, fieldErrors);
  }
  if (text && typeof payload === "string") {
    throw new Error("Máy chủ trả về dữ liệu không đúng định dạng.");
  }
  return payload as T;
}
