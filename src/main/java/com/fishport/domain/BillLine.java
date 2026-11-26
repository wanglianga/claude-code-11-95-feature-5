package com.fishport.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

/** 账单行：某个版本上的一条明细（可为靠泊/过磅/冷藏/爽约/押金抵扣/押金退款/冲销） */
@Entity
@Table(name = "bill_lines")
public class BillLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "bill_version_id", nullable = false)
    private Long billVersionId;
    @Column(name = "appointment_id")
    private Long appointmentId;
    @Enumerated(EnumType.STRING)
    @Column(name = "line_type", nullable = false)
    private Types.BillingEntryType lineType;
    private String description;
    @Column(nullable = false)
    private BigDecimal amount;
    private BigDecimal quantity;
    @Column(name = "unit_rate")
    private BigDecimal unitRate;
    @Column(name = "rate_version")
    private String rateVersion;
    @Column(name = "billing_entry_id")
    private Long billingEntryId;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getBillVersionId() { return billVersionId; }
    public void setBillVersionId(Long billVersionId) { this.billVersionId = billVersionId; }
    public Long getAppointmentId() { return appointmentId; }
    public void setAppointmentId(Long appointmentId) { this.appointmentId = appointmentId; }
    public Types.BillingEntryType getLineType() { return lineType; }
    public void setLineType(Types.BillingEntryType lineType) { this.lineType = lineType; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getUnitRate() { return unitRate; }
    public void setUnitRate(BigDecimal unitRate) { this.unitRate = unitRate; }
    public String getRateVersion() { return rateVersion; }
    public void setRateVersion(String rateVersion) { this.rateVersion = rateVersion; }
    public Long getBillingEntryId() { return billingEntryId; }
    public void setBillingEntryId(Long billingEntryId) { this.billingEntryId = billingEntryId; }
}
