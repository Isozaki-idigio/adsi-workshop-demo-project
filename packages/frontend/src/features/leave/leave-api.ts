import { apiClient } from "@/lib/api-client";

export type LeaveType = "ANNUAL" | "CONDOLENCE" | "MARRIAGE" | "BEREAVEMENT";
export type LeaveUnit = "FULL_DAY" | "AM_HALF" | "PM_HALF";
export type LeaveRequestStatus = "PENDING" | "APPROVED" | "REJECTED" | "CANCELLED";

export interface LeaveResponse {
  id: string;
  leaveType: LeaveType;
  leaveTypeName: string;
  startDate: string;
  endDate: string;
  leaveUnit: LeaveUnit;
  reason: string | null;
  status: LeaveRequestStatus;
  leaveDays: number;
  approverName: string | null;
  rejectReason: string | null;
  createdAt: string;
}

export interface PendingLeaveResponse {
  id: string;
  requesterId: string;
  requesterName: string;
  leaveType: LeaveType;
  leaveTypeName: string;
  startDate: string;
  endDate: string;
  leaveUnit: LeaveUnit;
  reason: string | null;
  leaveDays: number;
  status: LeaveRequestStatus;
  version: number;
  createdAt: string;
}

export interface LeaveBalanceResponse {
  leaveType: LeaveType;
  leaveTypeName: string;
  fiscalYear: number;
  totalDays: number;
  usedDays: number;
  carriedDays: number;
  remainingDays: number;
  expiresAt: string;
}

export interface LeaveBalanceSummaryResponse {
  balances: LeaveBalanceResponse[];
}

export interface LeaveCreateRequest {
  leaveType: LeaveType;
  startDate: string;
  endDate: string;
  leaveUnit: LeaveUnit;
  reason?: string;
}

export function createLeave(
  requesterId: string,
  request: LeaveCreateRequest,
): Promise<LeaveResponse> {
  return apiClient.post<LeaveResponse>(
    `/api/leaves?requesterId=${requesterId}`,
    request,
  );
}

export function fetchLeaves(
  requesterId: string,
  status?: LeaveRequestStatus,
): Promise<LeaveResponse[]> {
  const params = new URLSearchParams({ requesterId });
  if (status) {
    params.set("status", status);
  }
  return apiClient.get<LeaveResponse[]>(`/api/leaves?${params.toString()}`);
}

export function cancelLeave(
  id: string,
  requesterId: string,
  version: number,
): Promise<LeaveResponse> {
  return apiClient.patch<LeaveResponse>(
    `/api/leaves/${id}/cancel?requesterId=${requesterId}&version=${version}`,
  );
}

export function fetchPendingLeaves(
  managerId: string,
): Promise<PendingLeaveResponse[]> {
  return apiClient.get<PendingLeaveResponse[]>(
    `/api/leaves/pending?managerId=${managerId}`,
  );
}

export function approveLeave(
  id: string,
  approverId: string,
  version: number,
): Promise<LeaveResponse> {
  return apiClient.patch<LeaveResponse>(
    `/api/leaves/${id}/approve?approverId=${approverId}&version=${version}`,
  );
}

export function rejectLeave(
  id: string,
  approverId: string,
  reason: string,
  version: number,
): Promise<LeaveResponse> {
  return apiClient.patch<LeaveResponse>(
    `/api/leaves/${id}/reject?approverId=${approverId}`,
    { reason, version },
  );
}

export function fetchLeaveBalance(
  employeeId: string,
): Promise<LeaveBalanceSummaryResponse> {
  return apiClient.get<LeaveBalanceSummaryResponse>(
    `/api/leaves/balance?employeeId=${employeeId}`,
  );
}
