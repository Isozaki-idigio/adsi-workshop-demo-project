package com.example.attendance.leave.service;

import com.example.attendance.employee.entity.Employee;
import com.example.attendance.employee.repository.EmployeeRepository;
import com.example.attendance.leave.dto.LeaveBalanceResponse;
import com.example.attendance.leave.dto.LeaveBalanceSummaryResponse;
import com.example.attendance.leave.dto.LeaveCreateRequest;
import com.example.attendance.leave.dto.LeaveResponse;
import com.example.attendance.leave.dto.PendingLeaveResponse;
import com.example.attendance.leave.entity.LeaveBalance;
import com.example.attendance.leave.entity.LeaveRequestStatus;
import com.example.attendance.leave.entity.LeaveUnit;
import com.example.attendance.leave.entity.PaidLeaveRequest;
import com.example.attendance.leave.repository.LeaveBalanceRepository;
import com.example.attendance.leave.repository.PaidLeaveRequestRepository;
import com.github.f4b6a3.uuid.UuidCreator;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@Transactional(readOnly = true)
public class LeaveServiceImpl implements LeaveService {

    private final PaidLeaveRequestRepository leaveRequestRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final EmployeeRepository employeeRepository;

    public LeaveServiceImpl(
            PaidLeaveRequestRepository leaveRequestRepository,
            LeaveBalanceRepository leaveBalanceRepository,
            EmployeeRepository employeeRepository) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.employeeRepository = employeeRepository;
    }

    @Override
    @Transactional
    public LeaveResponse create(UUID requesterId, LeaveCreateRequest request) {
        var requester = findEmployeeOrThrow(requesterId);

        validateDates(request);
        var leaveDays = calculateLeaveDays(request);
        deductBalance(requesterId, request.leaveType(), leaveDays);

        var leaveRequest = PaidLeaveRequest.builder()
                .id(UuidCreator.getTimeOrderedEpoch())
                .requester(requester)
                .leaveType(request.leaveType())
                .startDate(request.startDate())
                .endDate(request.endDate())
                .leaveUnit(request.leaveUnit())
                .reason(request.reason())
                .status(LeaveRequestStatus.PENDING)
                .leaveDays(leaveDays)
                .build();

        if (requester.isManager()) {
            leaveRequest.setStatus(LeaveRequestStatus.APPROVED);
            leaveRequest.setApprover(requester);
        }

        var saved = leaveRequestRepository.save(leaveRequest);
        log.info("Leave request created: id={}, requester={}, days={}", saved.getId(), requesterId, leaveDays);
        return LeaveResponse.from(saved);
    }

    @Override
    public List<LeaveResponse> findByRequester(UUID requesterId, LeaveRequestStatus status) {
        List<PaidLeaveRequest> requests;
        if (status != null) {
            requests = leaveRequestRepository
                    .findByRequesterIdAndStatusOrderByCreatedAtDesc(requesterId, status);
        } else {
            requests = leaveRequestRepository
                    .findByRequesterIdOrderByCreatedAtDesc(requesterId);
        }
        return requests.stream()
                .map(LeaveResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public LeaveResponse cancel(UUID leaveRequestId, UUID requesterId, Long version) {
        var leaveRequest = findLeaveRequestOrThrow(leaveRequestId);

        if (!leaveRequest.getRequester().getId().equals(requesterId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the requester can cancel");
        }
        if (leaveRequest.getStatus() != LeaveRequestStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only PENDING requests can be cancelled");
        }
        validateVersion(leaveRequest, version);

        leaveRequest.setStatus(LeaveRequestStatus.CANCELLED);
        restoreBalance(requesterId, leaveRequest.getLeaveType(), leaveRequest.getLeaveDays());

        var saved = leaveRequestRepository.save(leaveRequest);
        log.info("Leave request cancelled: id={}, requester={}", leaveRequestId, requesterId);
        return LeaveResponse.from(saved);
    }

    @Override
    public List<PendingLeaveResponse> findPending(UUID managerId) {
        var manager = findEmployeeOrThrow(managerId);
        var departmentId = manager.getDepartment().getId();
        var requests = leaveRequestRepository
                .findByRequesterDepartmentIdAndStatusOrderByCreatedAtDesc(
                        departmentId, LeaveRequestStatus.PENDING);
        return requests.stream()
                .map(PendingLeaveResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public LeaveResponse approve(UUID leaveRequestId, UUID approverId, Long version) {
        var leaveRequest = findLeaveRequestOrThrow(leaveRequestId);
        var approver = findEmployeeOrThrow(approverId);

        validateApprover(leaveRequest, approver);
        validateVersion(leaveRequest, version);

        leaveRequest.setStatus(LeaveRequestStatus.APPROVED);
        leaveRequest.setApprover(approver);

        var saved = leaveRequestRepository.save(leaveRequest);
        log.info("Leave request approved: id={}, approver={}", leaveRequestId, approverId);
        return LeaveResponse.from(saved);
    }

    @Override
    @Transactional
    public LeaveResponse reject(UUID leaveRequestId, UUID approverId, String reason, Long version) {
        var leaveRequest = findLeaveRequestOrThrow(leaveRequestId);
        var approver = findEmployeeOrThrow(approverId);

        validateApprover(leaveRequest, approver);
        validateVersion(leaveRequest, version);

        leaveRequest.setStatus(LeaveRequestStatus.REJECTED);
        leaveRequest.setApprover(approver);
        leaveRequest.setRejectReason(reason);

        restoreBalance(leaveRequest.getRequester().getId(),
                leaveRequest.getLeaveType(), leaveRequest.getLeaveDays());

        var saved = leaveRequestRepository.save(leaveRequest);
        log.info("Leave request rejected: id={}, approver={}", leaveRequestId, approverId);
        return LeaveResponse.from(saved);
    }

    @Override
    public LeaveBalanceSummaryResponse getBalance(UUID employeeId) {
        var balances = leaveBalanceRepository
                .findByEmployeeIdAndExpiresAtAfter(employeeId, LocalDate.now());
        var responses = balances.stream()
                .map(LeaveBalanceResponse::from)
                .toList();
        return new LeaveBalanceSummaryResponse(responses);
    }

    private void validateDates(LeaveCreateRequest request) {
        if (request.startDate().isAfter(request.endDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Start date must be before or equal to end date");
        }
        if (request.leaveUnit() != LeaveUnit.FULL_DAY
                && !request.startDate().equals(request.endDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Half-day leave must have the same start and end date");
        }
        if (containsOnlyWeekends(request.startDate(), request.endDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Leave period must contain at least one weekday");
        }
    }

    BigDecimal calculateLeaveDays(LeaveCreateRequest request) {
        if (request.leaveUnit() != LeaveUnit.FULL_DAY) {
            return new BigDecimal("0.5");
        }
        long weekdays = countWeekdays(request.startDate(), request.endDate());
        return BigDecimal.valueOf(weekdays);
    }

    private long countWeekdays(LocalDate start, LocalDate end) {
        long count = 0;
        var current = start;
        while (!current.isAfter(end)) {
            var dow = current.getDayOfWeek();
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY) {
                count++;
            }
            current = current.plusDays(1);
        }
        return count;
    }

    private boolean containsOnlyWeekends(LocalDate start, LocalDate end) {
        return countWeekdays(start, end) == 0;
    }

    private void deductBalance(UUID employeeId, com.example.attendance.leave.entity.LeaveType leaveType, BigDecimal days) {
        int fiscalYear = getFiscalYear(LocalDate.now());
        var balance = leaveBalanceRepository
                .findByEmployeeIdAndLeaveTypeAndFiscalYear(employeeId, leaveType, fiscalYear)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "No leave balance found for this leave type"));

        if (balance.getRemainingDays().compareTo(days) < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Insufficient leave balance. Remaining: " + balance.getRemainingDays()
                            + ", Requested: " + days);
        }

        balance.setUsedDays(balance.getUsedDays().add(days));
        leaveBalanceRepository.save(balance);
    }

    private void restoreBalance(UUID employeeId, com.example.attendance.leave.entity.LeaveType leaveType, BigDecimal days) {
        int fiscalYear = getFiscalYear(LocalDate.now());
        var balance = leaveBalanceRepository
                .findByEmployeeIdAndLeaveTypeAndFiscalYear(employeeId, leaveType, fiscalYear)
                .orElse(null);
        if (balance != null) {
            balance.setUsedDays(balance.getUsedDays().subtract(days));
            leaveBalanceRepository.save(balance);
        }
    }

    private int getFiscalYear(LocalDate date) {
        return date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
    }

    private void validateApprover(PaidLeaveRequest leaveRequest, Employee approver) {
        var requesterDeptId = leaveRequest.getRequester().getDepartment().getId();
        var approverDeptId = approver.getDepartment().getId();

        if (!approverDeptId.equals(requesterDeptId) || !approver.isManager()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the department manager can approve/reject leave requests");
        }
    }

    private void validateVersion(PaidLeaveRequest leaveRequest, Long version) {
        if (!leaveRequest.getVersion().equals(version)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The leave request was modified by another user. Please refresh and try again.");
        }
    }

    private PaidLeaveRequest findLeaveRequestOrThrow(UUID id) {
        return leaveRequestRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(
                        "PaidLeaveRequest with id '%s' was not found".formatted(id)));
    }

    private Employee findEmployeeOrThrow(UUID employeeId) {
        return employeeRepository.findById(employeeId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Employee with id '%s' was not found".formatted(employeeId)));
    }
}
