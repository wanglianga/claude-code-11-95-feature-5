package com.fishport.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 计费账项：只追加。idempotency_key 保证同一业务事实不重复记账；差错更正只追加冲销项 */
@Entity
@Table(name = "billing_entries")
public class BillingEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "voyage_id", nullable = false)
    private Long voyageId;
    @Column(name = "appointment_id")
    private Long appointmentId;
    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false)
    private Types.BillingEntryType entryType;
    @Column(nullable = false)
    private BigDecimal amount;
    private BigDecimal quantity;
    @Column(name = "unit_rate")
    private BigDecimal unitRate;
    @Column(name = "rate_card_id")
    private Long rateCardId;
    @Column(name = "rate_version")
    private String rateVersion;
    private String description;
    private String reference;
    @Column(name = "idempotency_key", nullable = false, unique = true)
    private String idempotencyKey;
    @Column(name = "reverses_entry_id")
    private Long reversesEntryId;
    @Column(name = "created_by")
    private String createdBy;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getVoyageId() { return voyageId; }
    public void setVoyageId(Long voyageId) { this.voyageId = voyageId; }
    public Long getAppointmentId() { return appointmentId; }
    public void setAppointmentId(Long appointmentId) { this.appointmentId = appointmentId; }
    public Types.BillingEntryType getEntryType() { return entryType; }
    public void setEntryType(Types.BillingEntryType entryType) { this.entryType = entryType; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getUnitRate() { return unitRate; }
    public void setUnitRate(BigDecimal unitRate) { this.unitRate = unitRate; }
    public Long getRateCardId() { return rateCardId; }
    public void setRateCardId(Long rateCardId) { this.rateCardId = rateCardId; }
    public String getRateVersion() { return rateVersion; }
    public void setRateVersion(String rateVersion) { this.rateVersion = rateVersion; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public Long getReversesEntryId() { return reversesEntryId; }
    public void setReversesEntryId(Long reversesEntryId) { this.reversesEntryId = reversesEntryId; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
