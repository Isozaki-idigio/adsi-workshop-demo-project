package com.example.attendance.leave.service;

import com.example.attendance.leave.dto.LeaveBalanceSummaryResponse;
import com.example.attendance.leave.dto.LeaveCreateRequest;
import com.example.attendance.leave.dto.LeaveResponse;
import com.example.attendance.leave.dto.PendingLeaveResponse;
import com.example.attendance.leave.entity.LeaveRequestStatus;

import java.util.List;
import java.util.UUID;

public interface LeaveService {

    LeaveResponse create(UUID requesterId, LeaveCreateRequest request);

    List<LeaveResponse> findByRequester(UUID requesterId, LeaveRequestStatus status);

    LeaveResponse cancel(UUID leaveRequestId, UUID requesterId, Long version);

    List<PendingLeaveResponse> findPending(UUID managerId);

    LeaveResponse approve(UUID leaveRequestId, UUID approverId, Long version);

    LeaveResponse reject(UUID leaveRequestId, UUID approverId, String reason, Long version);

    LeaveBalanceSummaryResponse getBalance(UUID employeeId);
}
