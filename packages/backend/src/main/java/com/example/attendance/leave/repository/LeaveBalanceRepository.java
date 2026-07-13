package com.example.attendance.leave.repository;

import com.example.attendance.leave.entity.LeaveBalance;
import com.example.attendance.leave.entity.LeaveType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, UUID> {

    List<LeaveBalance> findByEmployeeIdAndExpiresAtAfter(UUID employeeId, LocalDate date);

    Optional<LeaveBalance> findByEmployeeIdAndLeaveTypeAndFiscalYear(
            UUID employeeId, LeaveType leaveType, int fiscalYear);

    List<LeaveBalance> findByEmployeeId(UUID employeeId);
}
