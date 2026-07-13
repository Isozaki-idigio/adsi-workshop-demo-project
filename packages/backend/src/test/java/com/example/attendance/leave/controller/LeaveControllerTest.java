package com.example.attendance.leave.controller;

import com.example.attendance.leave.dto.LeaveBalanceResponse;
import com.example.attendance.leave.dto.LeaveBalanceSummaryResponse;
import com.example.attendance.leave.dto.LeaveResponse;
import com.example.attendance.leave.dto.PendingLeaveResponse;
import com.example.attendance.leave.entity.LeaveRequestStatus;
import com.example.attendance.leave.entity.LeaveType;
import com.example.attendance.leave.entity.LeaveUnit;
import com.example.attendance.leave.service.LeaveService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LeaveController.class)
@AutoConfigureMockMvc(addFilters = false)
class LeaveControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LeaveService leaveService;

    private final UUID requesterId = UUID.randomUUID();
    private final UUID managerId = UUID.randomUUID();

    @Test
    @DisplayName("POST /api/leaves - 有給申請が201で作成される")
    void create_returnsCreated() throws Exception {
        var response = new LeaveResponse(
                UUID.randomUUID(), LeaveType.ANNUAL, "年次有給休暇",
                LocalDate.of(2026, 7, 14), LocalDate.of(2026, 7, 16),
                LeaveUnit.FULL_DAY, "家庭の事情", LeaveRequestStatus.PENDING,
                new BigDecimal("3.0"), null, null, Instant.now()
        );

        when(leaveService.create(eq(requesterId), any())).thenReturn(response);

        mockMvc.perform(post("/api/leaves")
                        .param("requesterId", requesterId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "leaveType": "ANNUAL",
                                  "startDate": "2026-07-14",
                                  "endDate": "2026-07-16",
                                  "leaveUnit": "FULL_DAY",
                                  "reason": "家庭の事情"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.leaveType").value("ANNUAL"))
                .andExpect(jsonPath("$.leaveDays").value(3.0))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("GET /api/leaves - 自分の申請一覧が200で返る")
    void findByRequester_returnsOk() throws Exception {
        var response = new LeaveResponse(
                UUID.randomUUID(), LeaveType.ANNUAL, "年次有給休暇",
                LocalDate.of(2026, 7, 14), LocalDate.of(2026, 7, 14),
                LeaveUnit.FULL_DAY, null, LeaveRequestStatus.APPROVED,
                new BigDecimal("1.0"), "佐藤管理", null, Instant.now()
        );

        when(leaveService.findByRequester(requesterId, null)).thenReturn(List.of(response));

        mockMvc.perform(get("/api/leaves")
                        .param("requesterId", requesterId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].leaveTypeName").value("年次有給休暇"));
    }

    @Test
    @DisplayName("PATCH /api/leaves/{id}/cancel - 取り下げが200で返る")
    void cancel_returnsOk() throws Exception {
        var id = UUID.randomUUID();
        var response = new LeaveResponse(
                id, LeaveType.ANNUAL, "年次有給休暇",
                LocalDate.of(2026, 7, 14), LocalDate.of(2026, 7, 14),
                LeaveUnit.FULL_DAY, null, LeaveRequestStatus.CANCELLED,
                new BigDecimal("1.0"), null, null, Instant.now()
        );

        when(leaveService.cancel(id, requesterId, 0L)).thenReturn(response);

        mockMvc.perform(patch("/api/leaves/{id}/cancel", id)
                        .param("requesterId", requesterId.toString())
                        .param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    @DisplayName("GET /api/leaves/pending - 承認待ち一覧が200で返る")
    void findPending_returnsOk() throws Exception {
        var response = new PendingLeaveResponse(
                UUID.randomUUID(), requesterId, "田中太郎",
                LeaveType.ANNUAL, "年次有給休暇",
                LocalDate.of(2026, 7, 14), LocalDate.of(2026, 7, 16),
                LeaveUnit.FULL_DAY, "家庭の事情", new BigDecimal("3.0"),
                LeaveRequestStatus.PENDING, 0L, Instant.now()
        );

        when(leaveService.findPending(managerId)).thenReturn(List.of(response));

        mockMvc.perform(get("/api/leaves/pending")
                        .param("managerId", managerId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].requesterName").value("田中太郎"))
                .andExpect(jsonPath("$[0].leaveDays").value(3.0));
    }

    @Test
    @DisplayName("PATCH /api/leaves/{id}/approve - 承認が200で返る")
    void approve_returnsOk() throws Exception {
        var id = UUID.randomUUID();
        var response = new LeaveResponse(
                id, LeaveType.ANNUAL, "年次有給休暇",
                LocalDate.of(2026, 7, 14), LocalDate.of(2026, 7, 14),
                LeaveUnit.FULL_DAY, null, LeaveRequestStatus.APPROVED,
                new BigDecimal("1.0"), "佐藤管理", null, Instant.now()
        );

        when(leaveService.approve(id, managerId, 0L)).thenReturn(response);

        mockMvc.perform(patch("/api/leaves/{id}/approve", id)
                        .param("approverId", managerId.toString())
                        .param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    @DisplayName("PATCH /api/leaves/{id}/reject - 却下が200で返る")
    void reject_returnsOk() throws Exception {
        var id = UUID.randomUUID();
        var response = new LeaveResponse(
                id, LeaveType.ANNUAL, "年次有給休暇",
                LocalDate.of(2026, 7, 14), LocalDate.of(2026, 7, 14),
                LeaveUnit.FULL_DAY, null, LeaveRequestStatus.REJECTED,
                new BigDecimal("1.0"), "佐藤管理", "業務上の都合", Instant.now()
        );

        when(leaveService.reject(eq(id), eq(managerId), eq("業務上の都合"), eq(0L)))
                .thenReturn(response);

        mockMvc.perform(patch("/api/leaves/{id}/reject", id)
                        .param("approverId", managerId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "reason": "業務上の都合", "version": 0 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectReason").value("業務上の都合"));
    }

    @Test
    @DisplayName("GET /api/leaves/balance - 残日数が200で返る")
    void getBalance_returnsOk() throws Exception {
        var balanceResponse = new LeaveBalanceResponse(
                LeaveType.ANNUAL, "年次有給休暇", 2026,
                new BigDecimal("20.0"), new BigDecimal("5.0"),
                new BigDecimal("10.0"), new BigDecimal("25.0"),
                LocalDate.of(2028, 3, 31)
        );
        var summary = new LeaveBalanceSummaryResponse(List.of(balanceResponse));

        when(leaveService.getBalance(requesterId)).thenReturn(summary);

        mockMvc.perform(get("/api/leaves/balance")
                        .param("employeeId", requesterId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balances[0].remainingDays").value(25.0))
                .andExpect(jsonPath("$.balances[0].leaveTypeName").value("年次有給休暇"));
    }
}
