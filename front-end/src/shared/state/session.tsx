"use client";

import { createContext, useContext, useEffect, useMemo, useState } from "react";
import type { Account } from "@/shared/model/account-types";
import type { CustomerProfile, Provider } from "@/shared/model/profile-types";
import {
  deleteSession,
  hasSessionCookies,
  getCurrentAccount,
} from "@/shared/model/session";
import {
  getCustomerProfile,
  getProviderProfile,
} from "@/shared/model/profiles";

type SessionValue = {
  account: Account | null;
  customerProfile: CustomerProfile | null;
  providerProfile: Provider | null;
  loading: boolean;
  refresh: () => Promise<Account | null>;
  signOut: () => Promise<void>;
};

const SessionContext = createContext<SessionValue | null>(null);

export function SessionProvider({ children }: { children: React.ReactNode }) {
  const [account, setAccount] = useState<Account | null>(null);
  const [customerProfile, setCustomerProfile] =
    useState<CustomerProfile | null>(null);
  const [providerProfile, setProviderProfile] = useState<Provider | null>(null);
  const [loading, setLoading] = useState(true);

  async function refresh() {
    try {
      if (!(await hasSessionCookies())) {
        setAccount(null);
        setCustomerProfile(null);
        setProviderProfile(null);
        return null;
      }
      const current = await getCurrentAccount();
      setAccount(current);
      if (current.role === "CUSTOMER") {
        try {
          setCustomerProfile(await getCustomerProfile());
        } catch {
          setCustomerProfile(null);
        }
      } else if (current.role === "PROVIDER") {
        try {
          setProviderProfile(await getProviderProfile());
        } catch {
          setProviderProfile(null);
        }
      }
      return current;
    } catch {
      setAccount(null);
      setCustomerProfile(null);
      setProviderProfile(null);
      return null;
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    let active = true;
    async function loadSession() {
      try {
        if (!(await hasSessionCookies()) || !active) return;

        const current = await getCurrentAccount();
        if (!active) return;
        setAccount(current);
        if (current.role === "CUSTOMER") {
          try {
            setCustomerProfile(await getCustomerProfile());
          } catch {
            setCustomerProfile(null);
          }
        } else if (current.role === "PROVIDER") {
          try {
            setProviderProfile(await getProviderProfile());
          } catch {
            setProviderProfile(null);
          }
        }
      } catch {
        if (!active) return;
        setAccount(null);
        setCustomerProfile(null);
        setProviderProfile(null);
      } finally {
        if (active) setLoading(false);
      }
    }

    void loadSession();
    return () => {
      active = false;
    };
  }, []);

  async function signOut() {
    try {
      await deleteSession();
    } catch {
      // Network failure: still clear local state; the server cookies are removed on the next successful call.
    }
    setAccount(null);
    setCustomerProfile(null);
    setProviderProfile(null);
  }

  const value = useMemo(
    () => ({
      account,
      customerProfile,
      providerProfile,
      loading,
      refresh,
      signOut,
    }),
    [account, customerProfile, providerProfile, loading],
  );
  return (
    <SessionContext.Provider value={value}>{children}</SessionContext.Provider>
  );
}

export function useSession() {
  const value = useContext(SessionContext);
  if (!value)
    throw new Error("useSession must be used inside SessionProvider.");
  return value;
}
