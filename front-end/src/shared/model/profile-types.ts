export type CustomerProfile = {
  displayName: string;
  phoneNumber: string;
  defaultAddress: string;
  updatedAt?: string;
  avatarUrl?: string | null;
};

export type ProviderCategory = {
  id: string;
  status: "PENDING" | "APPROVED" | "REJECTED";
  rejectionReason: string | null;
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

export type ProfileImageUploadResponse = {
  imageUrl: string;
};
