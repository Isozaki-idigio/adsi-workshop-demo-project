package com.example.attendance.leave.dto;

import com.example.attendance.leave.entity.LeaveRequestStatus;
import com.example.attendance.leave.entity.LeaveType;
import com.example.attendance.leave.entity.LeaveUnit;
import com.example.attendance.leave.entity.PaidLeaveRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record LeaveResponse(
        UUID id,
        LeaveType leaveType,
        String leaveTypeName,
        LocalDate startDate,
        LocalDate endDate,
        LeaveUnit leaveUnit,
        String reason,
        LeaveRequestStatus status,
        BigDecimal leaveDays,
        String approverName,
        String rejectReason,
        Instant createdAt
) {
    public static LeaveResponse from(PaidLeaveRequest request) {
        return new LeaveResponse(
                request.getId(),
                request.getLeaveType(),
                toDisplayName(request.getLeaveType()),
                request.getStartDate(),
                request.getEndDate(),
                request.getLeaveUnit(),
                request.getReason(),
                request.getStatus(),
                request.getLeaveDays(),
                request.getApprover() != null ? request.getApprover().getName() : null,
                request.getRejectReason(),
                request.getCreatedAt()
        );
    }

    private static String toDisplayName(LeaveType type) {
        return switch (type) {
            case ANNUAL -> "年次有給休暇";
            case CONDOLENCE -> "慶弔休暇";
            case MARRIAGE -> "結婚休暇";
            case BEREAVEMENT -> "忌引休暇";
        };
    }
}
