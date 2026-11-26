package com.fishport.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 账单版本：每次重发都追加一个不可变版本，前后版本均可追溯 */
@Entity
@Table(name = "bill_versions")
public class BillVersion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "bill_id", nullable = false)
    private Long billId;
    @Column(name = "version_no", nullable = false)
    private int versionNo;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Types.BillMode mode;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Types.BillStatus status;
    @Column(name = "rate_version")
    private String rateVersion;
    @Column(name = "total_charges", nullable = false)
    private BigDecimal totalCharges = BigDecimal.ZERO;
    @Column(name = "deposit_held", nullable = false)
    private BigDecimal depositHeld = BigDecimal.ZERO;
    @Column(name = "deposit_applied", nullable = false)
    private BigDecimal depositApplied = BigDecimal.ZERO;
    @Column(name = "deposit_refunded", nullable = false)
    private BigDecimal depositRefunded = BigDecimal.ZERO;
    @Column(name = "net_receivable", nullable = false)
    private BigDecimal netReceivable = BigDecimal.ZERO;
    @Column(name = "entry_watermark")
    private Long entryWatermark;
    private String note;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getBillId() { return billId; }
    public void setBillId(Long billId) { this.billId = billId; }
    public int getVersionNo() { return versionNo; }
    public void setVersionNo(int versionNo) { this.versionNo = versionNo; }
    public Types.BillMode getMode() { return mode; }
    public void setMode(Types.BillMode mode) { this.mode = mode; }
    public Types.BillStatus getStatus() { return status; }
    public void setStatus(Types.BillStatus status) { this.status = status; }
    public String getRateVersion() { return rateVersion; }
    public void setRateVersion(String rateVersion) { this.rateVersion = rateVersion; }
    public BigDecimal getTotalCharges() { return totalCharges; }
    public void setTotalCharges(BigDecimal totalCharges) { this.totalCharges = totalCharges; }
    public BigDecimal getDepositHeld() { return depositHeld; }
    public void setDepositHeld(BigDecimal depositHeld) { this.depositHeld = depositHeld; }
    public BigDecimal getDepositApplied() { return depositApplied; }
    public void setDepositApplied(BigDecimal depositApplied) { this.depositApplied = depositApplied; }
    public BigDecimal getDepositRefunded() { return depositRefunded; }
    public void setDepositRefunded(BigDecimal depositRefunded) { this.depositRefunded = depositRefunded; }
    public BigDecimal getNetReceivable() { return netReceivable; }
    public void setNetReceivable(BigDecimal netReceivable) { this.netReceivable = netReceivable; }
    public Long getEntryWatermark() { return entryWatermark; }
    public void setEntryWatermark(Long entryWatermark) { this.entryWatermark = entryWatermark; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
