import { render, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { createElement } from "react";
import { beforeEach, describe, expect, it, type Mock, vi } from "vitest";
import { useAuth, useLogout } from "@/features/auth/useAuth";
import { Header } from "./Header";

vi.mock("@/features/auth/useAuth", () => ({
  useAuth: vi.fn(),
  useLogout: vi.fn(),
}));

vi.mock("@/components/ui/button", () => ({
  Button: (props: Record<string, unknown>) => {
    const { variant, size, children, ...rest } = props;
    return createElement("button", { type: "button", ...rest }, children as string);
  },
}));

vi.mock("@/components/ui/separator", () => ({
  Separator: () => createElement("hr"),
}));

vi.mock("@/components/ui/sidebar", () => ({
  SidebarTrigger: () => createElement("button", { type: "button", "aria-label": "sidebar" }),
}));

vi.mock("lucide-react", () => ({
  LogOut: () => createElement("span", { "data-testid": "logout-icon" }, "LogOut"),
}));

const mockMutate = vi.fn();

function setupMocks(overrides?: {
  user?: { name: string; role: string } | null;
  logoutPending?: boolean;
}) {
  const { user = { name: "田中太郎", role: "ADMIN" }, logoutPending = false } = overrides ?? {};

  (useAuth as Mock).mockReturnValue({
    user,
    isLoading: false,
    isAuthenticated: !!user,
  });

  (useLogout as Mock).mockReturnValue({
    mutate: mockMutate,
    isPending: logoutPending,
  });
}

describe("Header - ログアウト", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    setupMocks();
  });

  it("ログイン中はログアウトボタンが表示される", () => {
    const { container } = render(<Header />);
    const view = within(container);

    expect(view.getByTestId("logout-icon")).toBeInTheDocument();
  });

  it("未ログイン時はログアウトボタンが表示されない", () => {
    setupMocks({ user: null });
    const { container } = render(<Header />);
    const view = within(container);

    expect(view.queryByTestId("logout-icon")).not.toBeInTheDocument();
  });

  it("ログアウトボタンを押すとmutateが呼ばれる", async () => {
    const { container } = render(<Header />);
    const user = userEvent.setup();

    const logoutButton = container.querySelector(
      'button:has([data-testid="logout-icon"])',
    ) as HTMLElement;
    await user.click(logoutButton);

    expect(mockMutate).toHaveBeenCalledTimes(1);
  });

  it("ログアウト処理中はボタンが無効化される", () => {
    setupMocks({ logoutPending: true });
    const { container } = render(<Header />);

    const logoutButton = container.querySelector(
      'button:has([data-testid="logout-icon"])',
    ) as HTMLElement;
    expect(logoutButton).toBeDisabled();
  });
});
