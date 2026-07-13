package com.example.attendance.leave.dto;

import com.example.attendance.leave.entity.LeaveRequestStatus;
import com.example.attendance.leave.entity.LeaveType;
import com.example.attendance.leave.entity.LeaveUnit;
import com.example.attendance.leave.entity.PaidLeaveRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PendingLeaveResponse(
        UUID id,
        UUID requesterId,
        String requesterName,
        LeaveType leaveType,
        String leaveTypeName,
        LocalDate startDate,
        LocalDate endDate,
        LeaveUnit leaveUnit,
        String reason,
        BigDecimal leaveDays,
        LeaveRequestStatus status,
        Long version,
        Instant createdAt
) {
    public static PendingLeaveResponse from(PaidLeaveRequest request) {
        return new PendingLeaveResponse(
                request.getId(),
                request.getRequester().getId(),
                request.getRequester().getName(),
                request.getLeaveType(),
                toDisplayName(request.getLeaveType()),
                request.getStartDate(),
                request.getEndDate(),
                request.getLeaveUnit(),
                request.getReason(),
                request.getLeaveDays(),
                request.getStatus(),
                request.getVersion(),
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
