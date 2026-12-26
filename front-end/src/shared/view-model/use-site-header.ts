import { useRouter } from "next/navigation";
import { useState } from "react";
import { useSession } from "@/shared/state/session";
import { useCategories } from "@/shared/view-model/use-categories";

export function useSiteHeaderViewModel() {
  const router = useRouter();
  const { account, customerProfile, providerProfile, signOut } = useSession();
  const {
    categories,
    loading: categoriesLoading,
    error: categoriesError,
  } = useCategories();
  const [menuOpen, setMenuOpen] = useState(false);
  const [accountOpen, setAccountOpen] = useState(false);
  const [logoutOpen, setLogoutOpen] = useState(false);
  const [signingOut, setSigningOut] = useState(false);

  async function handleSignOut() {
    setSigningOut(true);
    await signOut();
    setSigningOut(false);
    setLogoutOpen(false);
    setAccountOpen(false);
    router.push("/");
  }

  const avatarUrl =
    account?.role === "CUSTOMER"
      ? customerProfile?.avatarUrl
      : account?.role === "PROVIDER"
        ? providerProfile?.imageUrl
        : null;

  return {
    account,
    categories,
    categoriesLoading,
    categoriesError,
    menuOpen,
    setMenuOpen,
    accountOpen,
    setAccountOpen,
    logoutOpen,
    setLogoutOpen,
    signingOut,
    handleSignOut,
    avatarUrl,
  };
}
