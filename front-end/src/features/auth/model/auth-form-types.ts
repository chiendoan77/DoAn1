export type AuthRole = "CUSTOMER" | "PROVIDER";

export type AuthFormData = {
  email: string;
  phoneNumber: string;
  username: string;
  fullName: string;
  password: string;
  categoryIds: string[];
  address: string;
  description: string;
};

export function createEmptyAuthForm(): AuthFormData {
  return {
    email: "",
    phoneNumber: "",
    username: "",
    fullName: "",
    password: "",
    categoryIds: [],
    address: "",
    description: "",
  };
}
