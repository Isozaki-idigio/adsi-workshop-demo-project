import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import * as authApi from "./auth-api";
import { useLogout } from "./useAuth";

vi.mock("./auth-api", () => ({
  logout: vi.fn(),
  fetchCurrentUser: vi.fn(),
  login: vi.fn(),
}));

vi.mock("@/lib/api-client", () => ({
  withBasePath: (path: string) => path,
  apiClient: { get: vi.fn(), post: vi.fn() },
  ApiClientError: class extends Error {
    constructor(
      public status: number,
      public title: string,
      public detail: string,
    ) {
      super(detail);
    }
  },
}));

const mockReplace = vi.fn();

describe("useLogout", () => {
  let queryClient: QueryClient;

  beforeEach(() => {
    vi.clearAllMocks();
    queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    });

    Object.defineProperty(window, "location", {
      value: { replace: mockReplace, pathname: "/", href: "" },
      writable: true,
    });
  });

  function wrapper({ children }: { children: ReactNode }) {
    return createElement(QueryClientProvider, { client: queryClient }, children);
  }

  it("ログアウト成功後にクエリキャッシュがクリアされる", async () => {
    vi.mocked(authApi.logout).mockResolvedValue(undefined);
    queryClient.setQueryData(["auth", "me"], { id: "1", name: "テスト" });

    const { result } = renderHook(() => useLogout(), { wrapper });
    result.current.mutate();

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(queryClient.getQueryData(["auth", "me"])).toBeUndefined();
  });

  it("ログアウト成功後に/loginへ遷移する", async () => {
    vi.mocked(authApi.logout).mockResolvedValue(undefined);

    const { result } = renderHook(() => useLogout(), { wrapper });
    result.current.mutate();

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(mockReplace).toHaveBeenCalledWith("/login");
  });

  it("ログアウトAPI失敗時は遷移しない", async () => {
    vi.mocked(authApi.logout).mockRejectedValue(new Error("Network error"));

    const { result } = renderHook(() => useLogout(), { wrapper });
    result.current.mutate();

    await waitFor(() => expect(result.current.isError).toBe(true));
    expect(mockReplace).not.toHaveBeenCalled();
  });
});
