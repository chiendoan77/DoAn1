import React from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";

const mocks = vi.hoisted(() => ({
  apiRequest: vi.fn(),
}));

vi.mock("@/lib/api", () => ({
  apiRequest: mocks.apiRequest,
}));

import { SessionProvider, useSession } from "@/shared/state/session";

function SessionProbe() {
  const { account, loading } = useSession();
  return <p>{loading ? "loading" : (account?.email ?? "anonymous")}</p>;
}

function RefreshSessionButton() {
  const { refresh } = useSession();
  return <button onClick={() => void refresh()}>Refresh session</button>;
}

describe("session initialization", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("does not call the protected account API when the server reports no session cookies", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(
        new Response(JSON.stringify({ hasSession: false }), { status: 200 }),
      );
    vi.stubGlobal("fetch", fetchMock);

    render(
      <SessionProvider>
        <SessionProbe />
      </SessionProvider>,
    );

    expect(await screen.findByText("anonymous")).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith("/api/session", {
      cache: "no-store",
    });
    expect(mocks.apiRequest).not.toHaveBeenCalled();
  });

  it("loads the account when the server reports a session cookie", async () => {
    vi.stubGlobal(
      "fetch",
      vi
        .fn()
        .mockResolvedValue(
          new Response(JSON.stringify({ hasSession: true }), { status: 200 }),
        ),
    );
    mocks.apiRequest.mockResolvedValue({
      id: "customer-1",
      email: "customer@example.com",
      role: "CUSTOMER",
    });

    render(
      <SessionProvider>
        <SessionProbe />
      </SessionProvider>,
    );

    expect(await screen.findByText("customer@example.com")).toBeInTheDocument();
    expect(mocks.apiRequest).toHaveBeenCalledWith("me");
  });

  it("does not call the protected account API when refresh runs without session cookies", async () => {
    const user = userEvent.setup();
    const fetchMock = vi
      .fn()
      .mockResolvedValue(
        new Response(JSON.stringify({ hasSession: false }), { status: 200 }),
      );
    vi.stubGlobal("fetch", fetchMock);

    render(
      <SessionProvider>
        <SessionProbe />
        <RefreshSessionButton />
      </SessionProvider>,
    );

    expect(await screen.findByText("anonymous")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Refresh session" }));

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    expect(mocks.apiRequest).not.toHaveBeenCalled();
  });
});
