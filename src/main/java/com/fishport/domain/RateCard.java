package com.fishport.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 费率版本：每笔费用都记录当时使用的版本，账单可追溯 */
@Entity
@Table(name = "rate_cards")
public class RateCard {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String version;
    @Column(name = "berth_fee", nullable = false)
    private BigDecimal berthFee;
    @Column(name = "weigh_fee", nullable = false)
    private BigDecimal weighFee;
    @Column(name = "cold_per_ton_day", nullable = false)
    private BigDecimal coldPerTonDay;
    @Column(name = "deposit_per_slot", nullable = false)
    private BigDecimal depositPerSlot;
    @Column(name = "no_show_fee", nullable = false)
    private BigDecimal noShowFee;
    @Column(name = "cancel_cutoff_hours", nullable = false)
    private Integer cancelCutoffHours;
    @Column(name = "cold_rounding", nullable = false)
    private String coldRounding = "CEIL_24H";
    @Column(nullable = false)
    private boolean active = true;
    @Column(name = "effective_from", nullable = false)
    private LocalDateTime effectiveFrom = LocalDateTime.now();
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public BigDecimal getBerthFee() { return berthFee; }
    public void setBerthFee(BigDecimal berthFee) { this.berthFee = berthFee; }
    public BigDecimal getWeighFee() { return weighFee; }
    public void setWeighFee(BigDecimal weighFee) { this.weighFee = weighFee; }
    public BigDecimal getColdPerTonDay() { return coldPerTonDay; }
    public void setColdPerTonDay(BigDecimal coldPerTonDay) { this.coldPerTonDay = coldPerTonDay; }
    public BigDecimal getDepositPerSlot() { return depositPerSlot; }
    public void setDepositPerSlot(BigDecimal depositPerSlot) { this.depositPerSlot = depositPerSlot; }
    public BigDecimal getNoShowFee() { return noShowFee; }
    public void setNoShowFee(BigDecimal noShowFee) { this.noShowFee = noShowFee; }
    public Integer getCancelCutoffHours() { return cancelCutoffHours; }
    public void setCancelCutoffHours(Integer cancelCutoffHours) { this.cancelCutoffHours = cancelCutoffHours; }
    public String getColdRounding() { return coldRounding; }
    public void setColdRounding(String coldRounding) { this.coldRounding = coldRounding; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDateTime effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
