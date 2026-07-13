package com.example.attendance.leave.dto;

import com.example.attendance.leave.entity.LeaveBalance;
import com.example.attendance.leave.entity.LeaveType;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LeaveBalanceResponse(
        LeaveType leaveType,
        String leaveTypeName,
        int fiscalYear,
        BigDecimal totalDays,
        BigDecimal usedDays,
        BigDecimal carriedDays,
        BigDecimal remainingDays,
        LocalDate expiresAt
) {
    public static LeaveBalanceResponse from(LeaveBalance balance) {
        return new LeaveBalanceResponse(
                balance.getLeaveType(),
                toDisplayName(balance.getLeaveType()),
                balance.getFiscalYear(),
                balance.getTotalDays(),
                balance.getUsedDays(),
                balance.getCarriedDays(),
                balance.getRemainingDays(),
                balance.getExpiresAt()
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
