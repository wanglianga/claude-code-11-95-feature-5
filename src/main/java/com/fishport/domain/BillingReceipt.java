package com.fishport.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 外部支付/退款回执：receipt_no 唯一，重复回执不能重复扣退 */
@Entity
@Table(name = "billing_receipts")
public class BillingReceipt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "receipt_no", nullable = false, unique = true)
    private String receiptNo;
    @Column(name = "voyage_id", nullable = false)
    private Long voyageId;
    @Column(name = "bill_id")
    private Long billId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Types.ReceiptKind kind;
    @Column(nullable = false)
    private BigDecimal amount;
    @Column(nullable = false)
    private String status = "RECORDED";
    private String note;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getReceiptNo() { return receiptNo; }
    public void setReceiptNo(String receiptNo) { this.receiptNo = receiptNo; }
    public Long getVoyageId() { return voyageId; }
    public void setVoyageId(Long voyageId) { this.voyageId = voyageId; }
    public Long getBillId() { return billId; }
    public void setBillId(Long billId) { this.billId = billId; }
    public Types.ReceiptKind getKind() { return kind; }
    public void setKind(Types.ReceiptKind kind) { this.kind = kind; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
