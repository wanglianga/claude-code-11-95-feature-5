package com.fishport.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 请求 DTO 汇总 */
public final class Requests {

    private Requests() {
    }

    /** 许可申请：船号、船长与船员、计划海区、作业时间、渔具、目标物种及申报捕捞上限 */
    public record ApplyPermitRequest(
            @NotBlank String vesselNo,
            @NotBlank String captainName,
            @Positive int crewCount,
            String crewList,
            @NotBlank String areaCode,
            @NotNull LocalDateTime plannedStart,
            @NotNull LocalDateTime plannedEnd,
            @NotBlank String gearType,
            @NotNull List<Item> items) {
        public record Item(@NotBlank String speciesCode, @NotNull @Positive BigDecimal declaredLimitKg) {
        }
    }

    public record DeclareUnloadRequest(@NotBlank String speciesCode, @NotNull BigDecimal declaredKg) {
    }

    public record WeighTicketRequest(
            @NotBlank String ticketNo,
            @NotBlank String voyageNo,
            @NotBlank String speciesCode,
            @NotNull BigDecimal grossKg,
            @NotNull BigDecimal tareKg,
            LocalDateTime weighedAt) {
    }

    public record DisputeRequest(Long unloadRecordId, @NotBlank String type, String description) {
    }

    public record ResolveRequest(@NotBlank String resolution) {
    }

    public record NoteRequest(@NotBlank String content) {
    }

    public record BookAppointmentRequest(
            @NotBlank String voyageNo,
            @NotBlank String portCode,
            @NotBlank String mode,
            LocalDateTime requestedStart,
            LocalDateTime plannedArrival,
            @Positive int durationMin,
            @NotNull LocalDateTime latestFinish,
            BigDecimal expectedUnloadKg) {
    }

    public record ComputeRequest(@NotBlank String portCode, @NotNull LocalDate date, @NotBlank String mode) {
    }

    public record CheckinRequest(@NotNull LocalDateTime actualArrival) {
    }

    /** 模拟船舶终端事件 */
    public record TerminalEventRequest(@NotBlank String voyageNo, @NotBlank String eventType, String eventId) {
    }

    /** 完成靠泊：每个已完成靠泊计费一次 */
    public record BerthCompleteRequest(String at) {
    }

    /** 实际过磅批次：每个批次计费一次 */
    public record WeighBatchRequest(@NotBlank String batchNo, @NotNull BigDecimal weightKg,
                                    String ticketNo, LocalDateTime weighedAt) {
    }

    /** 冷藏入库 */
    public record ColdInRequest(@NotNull BigDecimal weightKg, LocalDateTime inAt) {
    }

    /** 冷藏出库：按 24 小时段向上取整计费 */
    public record ColdOutRequest(LocalDateTime outAt) {
    }

    /** 取消预约：OWNER_CANCEL（按提前量判定责任）/ PORT_CLOSURE（港方闭港不罚）/ NO_SHOW（爽约） */
    public record CancelAppointmentRequest(@NotBlank String reason, LocalDateTime at, String note) {
    }

    /** 出账/重发：FINAL 航次最终总账 / INCREMENTAL 分段出账 */
    public record IssueBillRequest(@NotBlank String mode, String note) {
    }

    /** 差错更正：只追加冲销项 */
    public record CorrectEntryRequest(@NotNull BigDecimal correctedAmount, String reason) {
    }

    /** 外部支付/退款回执：receiptNo 幂等 */
    public record BillingReceiptRequest(@NotBlank String receiptNo, @NotBlank String voyageNo,
                                        @NotBlank String kind, @NotNull BigDecimal amount, String note) {
    }
}
