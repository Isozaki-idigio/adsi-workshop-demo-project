package com.example.attendance.leave.repository;

import com.example.attendance.leave.entity.LeaveRequestStatus;
import com.example.attendance.leave.entity.PaidLeaveRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface PaidLeaveRequestRepository extends JpaRepository<PaidLeaveRequest, UUID> {

    List<PaidLeaveRequest> findByRequesterIdOrderByCreatedAtDesc(UUID requesterId);

    List<PaidLeaveRequest> findByRequesterIdAndStatusOrderByCreatedAtDesc(
            UUID requesterId, LeaveRequestStatus status);

    List<PaidLeaveRequest> findByRequesterDepartmentIdAndStatusOrderByCreatedAtDesc(
            UUID departmentId, LeaveRequestStatus status);

    List<PaidLeaveRequest> findByRequesterIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            UUID requesterId, LeaveRequestStatus status, LocalDate endDate, LocalDate startDate);
}
