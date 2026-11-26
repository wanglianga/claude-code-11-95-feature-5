package com.fishport.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 卸港预约：FIXED 固定时段 / ROLLING 滚动叫号 */
@Entity
@Table(name = "appointments")
public class Appointment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "appointment_no", nullable = false, unique = true)
    private String appointmentNo;
    @Column(name = "voyage_id", nullable = false)
    private Long voyageId;
    @Column(name = "port_id", nullable = false)
    private Long portId;
    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Types.ApptMode mode;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Types.ApptStatus status = Types.ApptStatus.BOOKED;
    /** 固定模式下申请/已通知的时段起点 */
    @Column(name = "requested_start")
    private LocalDateTime requestedStart;
    @Column(name = "planned_arrival")
    private LocalDateTime plannedArrival;
    @Column(name = "actual_arrival")
    private LocalDateTime actualArrival;
    @Column(name = "slot_start")
    private LocalDateTime slotStart;
    @Column(name = "slot_end")
    private LocalDateTime slotEnd;
    @Column(name = "duration_min", nullable = false)
    private Integer durationMin;
    @Column(name = "cleanup_min", nullable = false)
    private Integer cleanupMin = 5;
    @Column(name = "latest_finish", nullable = false)
    private LocalDateTime latestFinish;
    @Column(name = "expected_unload_kg", nullable = false)
    private BigDecimal expectedUnloadKg = BigDecimal.ZERO;
    /** 已通知的排队序号 */
    private Integer seq;
    @Column(name = "deadline_breach", nullable = false)
    private boolean deadlineBreach = false;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    @Version
    private Long version;

    // ---------------- 计费与押金 ----------------
    @Enumerated(EnumType.STRING)
    @Column(name = "deposit_status", nullable = false)
    private Types.DepositStatus depositStatus = Types.DepositStatus.NONE;
    @Column(name = "deposit_amount", nullable = false)
    private BigDecimal depositAmount = BigDecimal.ZERO;
    @Column(name = "deposit_applied_amount", nullable = false)
    private BigDecimal depositAppliedAmount = BigDecimal.ZERO;
    @Column(name = "deposit_refunded_amount", nullable = false)
    private BigDecimal depositRefundedAmount = BigDecimal.ZERO;
    @Column(name = "deposit_retained_amount", nullable = false)
    private BigDecimal depositRetainedAmount = BigDecimal.ZERO;
    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_liability", nullable = false)
    private Types.CancelLiability cancelLiability = Types.CancelLiability.NONE;
    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_reason")
    private Types.CancelReason cancelReason;
    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;
    @Column(name = "no_show", nullable = false)
    private boolean noShow = false;
    @Column(name = "berth_completed", nullable = false)
    private boolean berthCompleted = false;
    @Column(name = "berth_completed_at")
    private LocalDateTime berthCompletedAt;
    @Column(name = "resource_released", nullable = false)
    private boolean resourceReleased = false;
    @Column(name = "resource_released_at")
    private LocalDateTime resourceReleasedAt;
    @Column(name = "rate_card_id")
    private Long rateCardId;
    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getAppointmentNo() { return appointmentNo; }
    public void setAppointmentNo(String appointmentNo) { this.appointmentNo = appointmentNo; }
    public Long getVoyageId() { return voyageId; }
    public void setVoyageId(Long voyageId) { this.voyageId = voyageId; }
    public Long getPortId() { return portId; }
    public void setPortId(Long portId) { this.portId = portId; }
    public LocalDate getServiceDate() { return serviceDate; }
    public void setServiceDate(LocalDate serviceDate) { this.serviceDate = serviceDate; }
    public Types.ApptMode getMode() { return mode; }
    public void setMode(Types.ApptMode mode) { this.mode = mode; }
    public Types.ApptStatus getStatus() { return status; }
    public void setStatus(Types.ApptStatus status) { this.status = status; }
    public LocalDateTime getRequestedStart() { return requestedStart; }
    public void setRequestedStart(LocalDateTime requestedStart) { this.requestedStart = requestedStart; }
    public LocalDateTime getPlannedArrival() { return plannedArrival; }
    public void setPlannedArrival(LocalDateTime plannedArrival) { this.plannedArrival = plannedArrival; }
    public LocalDateTime getActualArrival() { return actualArrival; }
    public void setActualArrival(LocalDateTime actualArrival) { this.actualArrival = actualArrival; }
    public LocalDateTime getSlotStart() { return slotStart; }
    public void setSlotStart(LocalDateTime slotStart) { this.slotStart = slotStart; }
    public LocalDateTime getSlotEnd() { return slotEnd; }
    public void setSlotEnd(LocalDateTime slotEnd) { this.slotEnd = slotEnd; }
    public Integer getDurationMin() { return durationMin; }
    public void setDurationMin(Integer durationMin) { this.durationMin = durationMin; }
    public Integer getCleanupMin() { return cleanupMin; }
    public void setCleanupMin(Integer cleanupMin) { this.cleanupMin = cleanupMin; }
    public LocalDateTime getLatestFinish() { return latestFinish; }
    public void setLatestFinish(LocalDateTime latestFinish) { this.latestFinish = latestFinish; }
    public BigDecimal getExpectedUnloadKg() { return expectedUnloadKg; }
    public void setExpectedUnloadKg(BigDecimal expectedUnloadKg) { this.expectedUnloadKg = expectedUnloadKg; }
    public Integer getSeq() { return seq; }
    public void setSeq(Integer seq) { this.seq = seq; }
    public boolean isDeadlineBreach() { return deadlineBreach; }
    public void setDeadlineBreach(boolean deadlineBreach) { this.deadlineBreach = deadlineBreach; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public Types.DepositStatus getDepositStatus() { return depositStatus; }
    public void setDepositStatus(Types.DepositStatus depositStatus) { this.depositStatus = depositStatus; }
    public BigDecimal getDepositAmount() { return depositAmount; }
    public void setDepositAmount(BigDecimal depositAmount) { this.depositAmount = depositAmount; }
    public BigDecimal getDepositAppliedAmount() { return depositAppliedAmount; }
    public void setDepositAppliedAmount(BigDecimal depositAppliedAmount) { this.depositAppliedAmount = depositAppliedAmount; }
    public BigDecimal getDepositRefundedAmount() { return depositRefundedAmount; }
    public void setDepositRefundedAmount(BigDecimal depositRefundedAmount) { this.depositRefundedAmount = depositRefundedAmount; }
    public BigDecimal getDepositRetainedAmount() { return depositRetainedAmount; }
    public void setDepositRetainedAmount(BigDecimal depositRetainedAmount) { this.depositRetainedAmount = depositRetainedAmount; }
    public Types.CancelLiability getCancelLiability() { return cancelLiability; }
    public void setCancelLiability(Types.CancelLiability cancelLiability) { this.cancelLiability = cancelLiability; }
    public Types.CancelReason getCancelReason() { return cancelReason; }
    public void setCancelReason(Types.CancelReason cancelReason) { this.cancelReason = cancelReason; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(LocalDateTime cancelledAt) { this.cancelledAt = cancelledAt; }
    public boolean isNoShow() { return noShow; }
    public void setNoShow(boolean noShow) { this.noShow = noShow; }
    public boolean isBerthCompleted() { return berthCompleted; }
    public void setBerthCompleted(boolean berthCompleted) { this.berthCompleted = berthCompleted; }
    public LocalDateTime getBerthCompletedAt() { return berthCompletedAt; }
    public void setBerthCompletedAt(LocalDateTime berthCompletedAt) { this.berthCompletedAt = berthCompletedAt; }
    public boolean isResourceReleased() { return resourceReleased; }
    public void setResourceReleased(boolean resourceReleased) { this.resourceReleased = resourceReleased; }
    public LocalDateTime getResourceReleasedAt() { return resourceReleasedAt; }
    public void setResourceReleasedAt(LocalDateTime resourceReleasedAt) { this.resourceReleasedAt = resourceReleasedAt; }
    public Long getRateCardId() { return rateCardId; }
    public void setRateCardId(Long rateCardId) { this.rateCardId = rateCardId; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(LocalDateTime confirmedAt) { this.confirmedAt = confirmedAt; }
}
