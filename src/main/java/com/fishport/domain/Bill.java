package com.fishport.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 每个航次一张总账；两种结算方式必须得出相同最终应收与退款 */
@Entity
@Table(name = "bills")
public class Bill {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "bill_no", nullable = false, unique = true)
    private String billNo;
    @Column(name = "voyage_id", nullable = false, unique = true)
    private Long voyageId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Types.BillMode mode;
    @Column(name = "current_version", nullable = false)
    private int currentVersion = 0;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Types.BillStatus status = Types.BillStatus.PROVISIONAL;
    @Column(name = "rate_version")
    private String rateVersion;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getBillNo() { return billNo; }
    public void setBillNo(String billNo) { this.billNo = billNo; }
    public Long getVoyageId() { return voyageId; }
    public void setVoyageId(Long voyageId) { this.voyageId = voyageId; }
    public Types.BillMode getMode() { return mode; }
    public void setMode(Types.BillMode mode) { this.mode = mode; }
    public int getCurrentVersion() { return currentVersion; }
    public void setCurrentVersion(int currentVersion) { this.currentVersion = currentVersion; }
    public Types.BillStatus getStatus() { return status; }
    public void setStatus(Types.BillStatus status) { this.status = status; }
    public String getRateVersion() { return rateVersion; }
    public void setRateVersion(String rateVersion) { this.rateVersion = rateVersion; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
