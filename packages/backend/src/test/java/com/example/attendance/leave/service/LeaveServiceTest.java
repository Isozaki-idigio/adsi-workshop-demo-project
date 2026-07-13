package com.example.attendance.leave.service;

import com.example.attendance.department.entity.Department;
import com.example.attendance.employee.entity.Employee;
import com.example.attendance.employee.entity.Role;
import com.example.attendance.employee.repository.EmployeeRepository;
import com.example.attendance.leave.dto.LeaveCreateRequest;
import com.example.attendance.leave.entity.LeaveBalance;
import com.example.attendance.leave.entity.LeaveRequestStatus;
import com.example.attendance.leave.entity.LeaveType;
import com.example.attendance.leave.entity.LeaveUnit;
import com.example.attendance.leave.entity.PaidLeaveRequest;
import com.example.attendance.leave.repository.LeaveBalanceRepository;
import com.example.attendance.leave.repository.PaidLeaveRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaveServiceTest {

    @Mock
    private PaidLeaveRequestRepository leaveRequestRepository;

    @Mock
    private LeaveBalanceRepository leaveBalanceRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @InjectMocks
    private LeaveServiceImpl leaveService;

    private Department department;
    private Employee employee;
    private Employee manager;
    private LeaveBalance annualBalance;

    @BeforeEach
    void setUp() {
        department = Department.builder()
                .id(UUID.randomUUID())
                .name("開発部")
                .build();

        employee = Employee.builder()
                .id(UUID.randomUUID())
                .name("田中太郎")
                .email("tanaka@example.com")
                .department(department)
                .role(Role.EMPLOYEE)
                .isManager(false)
                .hireDate(LocalDate.of(2023, 4, 1))
                .build();

        manager = Employee.builder()
                .id(UUID.randomUUID())
                .name("佐藤管理")
                .email("admin@example.com")
                .department(department)
                .role(Role.ADMIN)
                .isManager(true)
                .hireDate(LocalDate.of(2020, 4, 1))
                .build();

        annualBalance = LeaveBalance.builder()
                .id(UUID.randomUUID())
                .employee(employee)
                .leaveType(LeaveType.ANNUAL)
                .fiscalYear(2026)
                .totalDays(new BigDecimal("20.0"))
                .usedDays(new BigDecimal("5.0"))
                .carriedDays(new BigDecimal("10.0"))
                .expiresAt(LocalDate.of(2028, 3, 31))
                .version(0L)
                .build();
    }

    @Nested
    @DisplayName("create - 有給申請")
    class Create {

        @Test
        @DisplayName("全日・連続3日（平日のみ）の申請が正常に作成される")
        void create_fullDayMultipleDays_createsRequest() {
            // Mon-Wed
            var request = new LeaveCreateRequest(
                    LeaveType.ANNUAL,
                    LocalDate.of(2026, 7, 13),
                    LocalDate.of(2026, 7, 15),
                    LeaveUnit.FULL_DAY,
                    "家庭の事情"
            );

            when(employeeRepository.findById(employee.getId())).thenReturn(Optional.of(employee));
            when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndFiscalYear(
                    employee.getId(), LeaveType.ANNUAL, 2026))
                    .thenReturn(Optional.of(annualBalance));
            when(leaveRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = leaveService.create(employee.getId(), request);

            assertThat(result.leaveDays()).isEqualByComparingTo(new BigDecimal("3"));
            assertThat(result.status()).isEqualTo(LeaveRequestStatus.PENDING);
        }

        @Test
        @DisplayName("半日休（午前）の申請が0.5日で作成される")
        void create_amHalf_createsWithHalfDay() {
            var request = new LeaveCreateRequest(
                    LeaveType.ANNUAL,
                    LocalDate.of(2026, 7, 14),
                    LocalDate.of(2026, 7, 14),
                    LeaveUnit.AM_HALF,
                    null
            );

            when(employeeRepository.findById(employee.getId())).thenReturn(Optional.of(employee));
            when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndFiscalYear(
                    employee.getId(), LeaveType.ANNUAL, 2026))
                    .thenReturn(Optional.of(annualBalance));
            when(leaveRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = leaveService.create(employee.getId(), request);

            assertThat(result.leaveDays()).isEqualByComparingTo(new BigDecimal("0.5"));
        }

        @Test
        @DisplayName("土日を含む期間は平日のみカウントされる")
        void create_periodIncludingWeekend_countsOnlyWeekdays() {
            // Thu-Mon (2 weekdays: Thu, Fri + Mon = 3, but Sat/Sun excluded)
            var request = new LeaveCreateRequest(
                    LeaveType.ANNUAL,
                    LocalDate.of(2026, 7, 9),  // Thu
                    LocalDate.of(2026, 7, 13), // Mon
                    LeaveUnit.FULL_DAY,
                    null
            );

            when(employeeRepository.findById(employee.getId())).thenReturn(Optional.of(employee));
            when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndFiscalYear(
                    employee.getId(), LeaveType.ANNUAL, 2026))
                    .thenReturn(Optional.of(annualBalance));
            when(leaveRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = leaveService.create(employee.getId(), request);

            assertThat(result.leaveDays()).isEqualByComparingTo(new BigDecimal("3"));
        }

        @Test
        @DisplayName("残日数不足の場合は409エラーになる")
        void create_insufficientBalance_throwsConflict() {
            annualBalance.setUsedDays(new BigDecimal("29.0")); // remaining = 1.0

            var request = new LeaveCreateRequest(
                    LeaveType.ANNUAL,
                    LocalDate.of(2026, 7, 13),
                    LocalDate.of(2026, 7, 14),
                    LeaveUnit.FULL_DAY,
                    null
            );

            when(employeeRepository.findById(employee.getId())).thenReturn(Optional.of(employee));
            when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndFiscalYear(
                    employee.getId(), LeaveType.ANNUAL, 2026))
                    .thenReturn(Optional.of(annualBalance));

            assertThatThrownBy(() -> leaveService.create(employee.getId(), request))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("Insufficient leave balance");
        }

        @Test
        @DisplayName("半日休で開始日≠終了日の場合は400エラーになる")
        void create_halfDayDifferentDates_throwsBadRequest() {
            var request = new LeaveCreateRequest(
                    LeaveType.ANNUAL,
                    LocalDate.of(2026, 7, 13),
                    LocalDate.of(2026, 7, 14),
                    LeaveUnit.AM_HALF,
                    null
            );

            when(employeeRepository.findById(employee.getId())).thenReturn(Optional.of(employee));

            assertThatThrownBy(() -> leaveService.create(employee.getId(), request))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("Half-day leave must have the same start and end date");
        }

        @Test
        @DisplayName("上長の申請は自動的にAPPROVEDになる")
        void create_manager_autoApproved() {
            var request = new LeaveCreateRequest(
                    LeaveType.ANNUAL,
                    LocalDate.of(2026, 7, 14),
                    LocalDate.of(2026, 7, 14),
                    LeaveUnit.FULL_DAY,
                    null
            );

            var managerBalance = LeaveBalance.builder()
                    .id(UUID.randomUUID())
                    .employee(manager)
                    .leaveType(LeaveType.ANNUAL)
                    .fiscalYear(2026)
                    .totalDays(new BigDecimal("20.0"))
                    .usedDays(new BigDecimal("0.0"))
                    .carriedDays(new BigDecimal("0.0"))
                    .expiresAt(LocalDate.of(2028, 3, 31))
                    .version(0L)
                    .build();

            when(employeeRepository.findById(manager.getId())).thenReturn(Optional.of(manager));
            when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndFiscalYear(
                    manager.getId(), LeaveType.ANNUAL, 2026))
                    .thenReturn(Optional.of(managerBalance));
            when(leaveRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = leaveService.create(manager.getId(), request);

            assertThat(result.status()).isEqualTo(LeaveRequestStatus.APPROVED);
        }

        @Test
        @DisplayName("過去日の事後申請が正常に作成される")
        void create_pastDate_createsRequest() {
            var request = new LeaveCreateRequest(
                    LeaveType.ANNUAL,
                    LocalDate.of(2026, 6, 15),
                    LocalDate.of(2026, 6, 15),
                    LeaveUnit.FULL_DAY,
                    "体調不良"
            );

            when(employeeRepository.findById(employee.getId())).thenReturn(Optional.of(employee));
            when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndFiscalYear(
                    employee.getId(), LeaveType.ANNUAL, 2026))
                    .thenReturn(Optional.of(annualBalance));
            when(leaveRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = leaveService.create(employee.getId(), request);

            assertThat(result.status()).isEqualTo(LeaveRequestStatus.PENDING);
            assertThat(result.startDate()).isEqualTo(LocalDate.of(2026, 6, 15));
        }
    }

    @Nested
    @DisplayName("cancel - 取り下げ")
    class Cancel {

        @Test
        @DisplayName("PENDING状態の申請を取り下げできる")
        void cancel_pending_succeeds() {
            var leaveRequest = PaidLeaveRequest.builder()
                    .id(UUID.randomUUID())
                    .requester(employee)
                    .leaveType(LeaveType.ANNUAL)
                    .startDate(LocalDate.of(2026, 7, 14))
                    .endDate(LocalDate.of(2026, 7, 14))
                    .leaveUnit(LeaveUnit.FULL_DAY)
                    .status(LeaveRequestStatus.PENDING)
                    .leaveDays(new BigDecimal("1.0"))
                    .version(0L)
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();

            when(leaveRequestRepository.findById(leaveRequest.getId()))
                    .thenReturn(Optional.of(leaveRequest));
            when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndFiscalYear(
                    employee.getId(), LeaveType.ANNUAL, 2026))
                    .thenReturn(Optional.of(annualBalance));
            when(leaveRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = leaveService.cancel(leaveRequest.getId(), employee.getId(), 0L);

            assertThat(result.status()).isEqualTo(LeaveRequestStatus.CANCELLED);
        }

        @Test
        @DisplayName("APPROVED状態の申請は取り下げできない")
        void cancel_approved_throwsConflict() {
            var leaveRequest = PaidLeaveRequest.builder()
                    .id(UUID.randomUUID())
                    .requester(employee)
                    .status(LeaveRequestStatus.APPROVED)
                    .leaveDays(new BigDecimal("1.0"))
                    .version(0L)
                    .build();

            when(leaveRequestRepository.findById(leaveRequest.getId()))
                    .thenReturn(Optional.of(leaveRequest));

            assertThatThrownBy(() ->
                    leaveService.cancel(leaveRequest.getId(), employee.getId(), 0L))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("Only PENDING requests can be cancelled");
        }
    }

    @Nested
    @DisplayName("approve - 承認")
    class Approve {

        @Test
        @DisplayName("部署の上長が承認できる")
        void approve_departmentManager_succeeds() {
            var leaveRequest = PaidLeaveRequest.builder()
                    .id(UUID.randomUUID())
                    .requester(employee)
                    .leaveType(LeaveType.ANNUAL)
                    .status(LeaveRequestStatus.PENDING)
                    .leaveDays(new BigDecimal("1.0"))
                    .version(0L)
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();

            when(leaveRequestRepository.findById(leaveRequest.getId()))
                    .thenReturn(Optional.of(leaveRequest));
            when(employeeRepository.findById(manager.getId()))
                    .thenReturn(Optional.of(manager));
            when(leaveRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = leaveService.approve(leaveRequest.getId(), manager.getId(), 0L);

            assertThat(result.status()).isEqualTo(LeaveRequestStatus.APPROVED);
        }

        @Test
        @DisplayName("上長でない社員が承認しようとすると403エラー")
        void approve_notManager_throwsForbidden() {
            var otherEmployee = Employee.builder()
                    .id(UUID.randomUUID())
                    .department(department)
                    .isManager(false)
                    .build();

            var leaveRequest = PaidLeaveRequest.builder()
                    .id(UUID.randomUUID())
                    .requester(employee)
                    .status(LeaveRequestStatus.PENDING)
                    .version(0L)
                    .build();

            when(leaveRequestRepository.findById(leaveRequest.getId()))
                    .thenReturn(Optional.of(leaveRequest));
            when(employeeRepository.findById(otherEmployee.getId()))
                    .thenReturn(Optional.of(otherEmployee));

            assertThatThrownBy(() ->
                    leaveService.approve(leaveRequest.getId(), otherEmployee.getId(), 0L))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("Only the department manager");
        }

        @Test
        @DisplayName("楽観ロックエラーで409が返る")
        void approve_versionMismatch_throwsConflict() {
            var leaveRequest = PaidLeaveRequest.builder()
                    .id(UUID.randomUUID())
                    .requester(employee)
                    .status(LeaveRequestStatus.PENDING)
                    .version(1L)
                    .build();

            when(leaveRequestRepository.findById(leaveRequest.getId()))
                    .thenReturn(Optional.of(leaveRequest));
            when(employeeRepository.findById(manager.getId()))
                    .thenReturn(Optional.of(manager));

            assertThatThrownBy(() ->
                    leaveService.approve(leaveRequest.getId(), manager.getId(), 0L))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("modified by another user");
        }
    }

    @Nested
    @DisplayName("reject - 却下")
    class Reject {

        @Test
        @DisplayName("却下すると理由が保存され残日数が復元される")
        void reject_succeeds_restoresBalance() {
            var leaveRequest = PaidLeaveRequest.builder()
                    .id(UUID.randomUUID())
                    .requester(employee)
                    .leaveType(LeaveType.ANNUAL)
                    .status(LeaveRequestStatus.PENDING)
                    .leaveDays(new BigDecimal("2.0"))
                    .version(0L)
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();

            when(leaveRequestRepository.findById(leaveRequest.getId()))
                    .thenReturn(Optional.of(leaveRequest));
            when(employeeRepository.findById(manager.getId()))
                    .thenReturn(Optional.of(manager));
            when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndFiscalYear(
                    employee.getId(), LeaveType.ANNUAL, 2026))
                    .thenReturn(Optional.of(annualBalance));
            when(leaveRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            var result = leaveService.reject(
                    leaveRequest.getId(), manager.getId(), "業務上の都合", 0L);

            assertThat(result.status()).isEqualTo(LeaveRequestStatus.REJECTED);
            assertThat(result.rejectReason()).isEqualTo("業務上の都合");

            var balanceCaptor = ArgumentCaptor.forClass(LeaveBalance.class);
            verify(leaveBalanceRepository).save(balanceCaptor.capture());
            assertThat(balanceCaptor.getValue().getUsedDays())
                    .isEqualByComparingTo(new BigDecimal("3.0")); // 5.0 - 2.0
        }
    }

    @Nested
    @DisplayName("findPending - 承認待ち一覧")
    class FindPending {

        @Test
        @DisplayName("自部署メンバーのPENDING申請のみ返す")
        void findPending_returnsDepartmentPending() {
            var pendingRequest = PaidLeaveRequest.builder()
                    .id(UUID.randomUUID())
                    .requester(employee)
                    .leaveType(LeaveType.ANNUAL)
                    .startDate(LocalDate.of(2026, 7, 14))
                    .endDate(LocalDate.of(2026, 7, 14))
                    .leaveUnit(LeaveUnit.FULL_DAY)
                    .status(LeaveRequestStatus.PENDING)
                    .leaveDays(new BigDecimal("1.0"))
                    .version(0L)
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();

            when(employeeRepository.findById(manager.getId())).thenReturn(Optional.of(manager));
            when(leaveRequestRepository
                    .findByRequesterDepartmentIdAndStatusOrderByCreatedAtDesc(
                            department.getId(), LeaveRequestStatus.PENDING))
                    .thenReturn(List.of(pendingRequest));

            var result = leaveService.findPending(manager.getId());

            assertThat(result).hasSize(1);
            assertThat(result.get(0).requesterName()).isEqualTo("田中太郎");
        }
    }

    @Nested
    @DisplayName("getBalance - 残日数取得")
    class GetBalance {

        @Test
        @DisplayName("有効期限内の残日数を返す")
        void getBalance_returnsValidBalances() {
            when(leaveBalanceRepository.findByEmployeeIdAndExpiresAtAfter(
                    any(UUID.class), any(LocalDate.class)))
                    .thenReturn(List.of(annualBalance));

            var result = leaveService.getBalance(employee.getId());

            assertThat(result.balances()).hasSize(1);
            assertThat(result.balances().get(0).remainingDays())
                    .isEqualByComparingTo(new BigDecimal("25.0")); // 20 + 10 - 5
        }
    }
}
