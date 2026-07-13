import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { clockIn, clockOut, updateMemo } from "./attendance-api";

describe("attendance-api メモ機能", () => {
  const mockFetch = vi.fn();

  beforeEach(() => {
    vi.stubGlobal("fetch", mockFetch);
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  function mockJsonResponse(status: number, body: unknown) {
    const text = JSON.stringify(body);
    return Promise.resolve({
      ok: status >= 200 && status < 300,
      status,
      json: () => Promise.resolve(body),
      text: () => Promise.resolve(text),
    } as Response);
  }

  it("clockIn はmemoをリクエストボディに含めて送信する", async () => {
    mockFetch.mockReturnValue(
      mockJsonResponse(201, {
        id: "rec-1",
        workDate: "2025-01-15",
        clockIn: "2025-01-15T00:00:00Z",
        clockOut: null,
        clockInMemo: "朝会あり",
        clockOutMemo: null,
        corrected: false,
      }),
    );

    const result = await clockIn({ employeeId: "emp-1", memo: "朝会あり" });

    expect(mockFetch).toHaveBeenCalledWith(
      "/api/attendance/clock-in",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ employeeId: "emp-1", memo: "朝会あり" }),
      }),
    );
    expect(result.clockInMemo).toBe("朝会あり");
    expect(result.clockOutMemo).toBeNull();
  });

  it("clockOut はmemoをリクエストボディに含めて送信する", async () => {
    mockFetch.mockReturnValue(
      mockJsonResponse(200, {
        id: "rec-1",
        workDate: "2025-01-15",
        clockIn: "2025-01-15T00:00:00Z",
        clockOut: "2025-01-15T09:00:00Z",
        clockInMemo: "朝会あり",
        clockOutMemo: "定時退社",
        corrected: false,
      }),
    );

    const result = await clockOut({ employeeId: "emp-1", memo: "定時退社" });

    expect(mockFetch).toHaveBeenCalledWith(
      "/api/attendance/clock-out",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ employeeId: "emp-1", memo: "定時退社" }),
      }),
    );
    expect(result.clockInMemo).toBe("朝会あり");
    expect(result.clockOutMemo).toBe("定時退社");
  });

  it("updateMemo はPATCHでメモを更新する", async () => {
    mockFetch.mockReturnValue(
      mockJsonResponse(200, {
        id: "rec-1",
        workDate: "2025-01-15",
        clockIn: "2025-01-15T00:00:00Z",
        clockOut: "2025-01-15T09:00:00Z",
        clockInMemo: "修正後メモ",
        clockOutMemo: "退勤修正",
        corrected: false,
      }),
    );

    const result = await updateMemo("rec-1", {
      clockInMemo: "修正後メモ",
      clockOutMemo: "退勤修正",
    });

    expect(mockFetch).toHaveBeenCalledWith(
      "/api/attendance/rec-1/memo",
      expect.objectContaining({
        method: "PATCH",
        body: JSON.stringify({ clockInMemo: "修正後メモ", clockOutMemo: "退勤修正" }),
      }),
    );
    expect(result.clockInMemo).toBe("修正後メモ");
    expect(result.clockOutMemo).toBe("退勤修正");
  });
});
