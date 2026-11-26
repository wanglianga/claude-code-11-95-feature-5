package com.fishport.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 冷藏进出库：入库记 in_at，出库按开始后每个 24 小时段向上取整计费 */
@Entity
@Table(name = "cold_storage_sessions")
public class ColdStorageSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "appointment_id", nullable = false)
    private Long appointmentId;
    @Column(name = "voyage_id", nullable = false)
    private Long voyageId;
    @Column(name = "weight_kg", nullable = false)
    private BigDecimal weightKg;
    @Column(name = "in_at", nullable = false)
    private LocalDateTime inAt;
    @Column(name = "out_at")
    private LocalDateTime outAt;
    @Column(nullable = false)
    private String status = "IN_STORAGE"; // IN_STORAGE / OUT
    private Integer segments;
    private BigDecimal fee;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getAppointmentId() { return appointmentId; }
    public void setAppointmentId(Long appointmentId) { this.appointmentId = appointmentId; }
    public Long getVoyageId() { return voyageId; }
    public void setVoyageId(Long voyageId) { this.voyageId = voyageId; }
    public BigDecimal getWeightKg() { return weightKg; }
    public void setWeightKg(BigDecimal weightKg) { this.weightKg = weightKg; }
    public LocalDateTime getInAt() { return inAt; }
    public void setInAt(LocalDateTime inAt) { this.inAt = inAt; }
    public LocalDateTime getOutAt() { return outAt; }
    public void setOutAt(LocalDateTime outAt) { this.outAt = outAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getSegments() { return segments; }
    public void setSegments(Integer segments) { this.segments = segments; }
    public BigDecimal getFee() { return fee; }
    public void setFee(BigDecimal fee) { this.fee = fee; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
