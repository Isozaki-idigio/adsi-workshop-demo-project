package com.example.attendance.leave.dto;

import java.util.List;

public record LeaveBalanceSummaryResponse(
        List<LeaveBalanceResponse> balances
) {}
