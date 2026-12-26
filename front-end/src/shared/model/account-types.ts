export type Account = {
  id: string;
  email: string;
  phoneNumber: string;
  username: string;
  fullName: string;
  role: "CUSTOMER" | "PROVIDER" | "ADMIN";
};
