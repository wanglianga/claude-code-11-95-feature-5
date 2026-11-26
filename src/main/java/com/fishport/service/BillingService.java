package com.fishport.service;

import com.fishport.domain.*;
import com.fishport.repo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 港口服务计费与结算：
 * <ul>
 *   <li>费率按版本管理（靠泊 600 / 过磅批次 200 / 冷藏 30 元每吨每天 / 押金 500 / 爽约 300 / 提前 2 小时取消免罚）；</li>
 *   <li>每个确认时段收押金；完成靠泊、实际过磅批次、冷藏出库分别计费，每笔账项记录当时费率版本；</li>
 *   <li>港方闭港/取消不罚并退回该预约押金，船东未提前 2 小时取消且未到港收爽约费；</li>
 *   <li>计费账项只追加，差错更正只追加冲销；外部回执按 receipt_no 幂等，不重复扣退；</li>
 *   <li>资源未确认释放不得退款；两种结算方式（航次总账 / 分段追加）由同一账项推导，最终应收退款一致。</li>
 * </ul>
 */
@Service
public class BillingService {

    private final RateCardRepository rateCardRepo;
    private final BillingEntryRepository entryRepo;
    private final WeighBatchRepository batchRepo;
    private final ColdStorageSessionRepository coldRepo;
    private final BillRepository billRepo;
    private final BillVersionRepository versionRepo;
    private final BillLineRepository lineRepo;
    private final BillingReceiptRepository receiptRepo;
    private final AppointmentRepository appointmentRepo;
    private final VoyageRepository voyageRepo;
    private final NotificationRepository notificationRepo;

    public BillingService(RateCardRepository rateCardRepo, BillingEntryRepository entryRepo,
                          WeighBatchRepository batchRepo, ColdStorageSessionRepository coldRepo,
                          BillRepository billRepo, BillVersionRepository versionRepo,
                          BillLineRepository lineRepo, BillingReceiptRepository receiptRepo,
                          AppointmentRepository appointmentRepo, VoyageRepository voyageRepo,
                          NotificationRepository notificationRepo) {
        this.rateCardRepo = rateCardRepo;
        this.entryRepo = entryRepo;
        this.batchRepo = batchRepo;
        this.coldRepo = coldRepo;
        this.billRepo = billRepo;
        this.versionRepo = versionRepo;
        this.lineRepo = lineRepo;
        this.receiptRepo = receiptRepo;
        this.appointmentRepo = appointmentRepo;
        this.voyageRepo = voyageRepo;
        this.notificationRepo = notificationRepo;
    }

    public record EntryResult(BillingEntry entry, boolean duplicate) {
    }

    public record DepositView(Long appointmentId, String appointmentNo, String status,
                              String cancelLiability, String cancelReason, boolean noShow,
                              BigDecimal depositAmount, BigDecimal depositApplied,
                              BigDecimal depositRefunded, BigDecimal depositRetained,
                              boolean resourceReleased, boolean berthCompleted) {
    }

    public record BillView(String billNo, Long voyageId, String mode, String status, int currentVersion,
                           BillVersion version, List<BillLine> lines, List<BillVersion> versions,
                           BigDecimal totalCharges, BigDecimal depositHeld, BigDecimal depositApplied,
                           BigDecimal depositRefunded, BigDecimal netReceivable,
                           BigDecimal paidReceived, BigDecimal refundedReceived, BigDecimal outstanding) {
    }

    public record Eligibility(boolean eligible, List<String> blockingReasons) {
    }

    public record ReplayResult(Voyage voyage, List<DepositView> appointments, List<BillingEntry> entries,
                               List<WeighBatch> weighBatches, List<ColdStorageSession> coldSessions,
                               List<BillingReceipt> receipts, BillView bill,
                               boolean appendOnlyConsistent, boolean depositsConsistent,
                               boolean noDuplicateCharges, boolean refundsGatedByRelease,
                               BigDecimal totalCharges, BigDecimal netReceivable, BigDecimal depositRefunded) {
    }

    // ---------------- 费率 ----------------

    public RateCard activeRate() {
        return rateCardRepo.findFirstByActiveTrueOrderByEffectiveFromDescIdDesc()
                .orElseThrow(() -> BizException.unprocessable("NO_RATE_CARD", "未配置生效费率版本"));
    }

    /** 每个确认时段收取押金（幂等：同一预约只收一次） */
    @Transactional
    public EntryResult ensureDeposit(Appointment appointment) {
        RateCard rate = activeRate();
        if (appointment.getRateCardId() == null) {
            appointment.setRateCardId(rate.getId());
        }
        if (appointment.getDepositStatus() == Types.DepositStatus.NONE) {
            appointment.setDepositAmount(rate.getDepositPerSlot());
            appointment.setDepositStatus(Types.DepositStatus.HELD);
            appointment.setConfirmedAt(LocalDateTime.now());
            appointmentRepo.save(appointment);
        }
        BillingEntry e = emit(appointment.getVoyageId(), appointment.getId(), Types.BillingEntryType.DEPOSIT_HELD,
                money(rate.getDepositPerSlot()), null, null, rate,
                "预约 " + appointment.getAppointmentNo() + " 确认时段押金",
                appointment.getAppointmentNo(), "DEPOSIT_HELD:" + appointment.getId(), "DISPATCHER");
        return new EntryResult(e, false);
    }

    // ---------------- 服务计费 ----------------

    /** 完成靠泊：每个已完成靠泊收一次靠泊费 */
    @Transactional
    public EntryResult markBerthCompleted(String appointmentNo, String actor) {
        Appointment a = loadAppointment(appointmentNo);
        if (a.isBerthCompleted()) {
            BillingEntry e = entryRepo.findByIdempotencyKey("BERTH:" + a.getId()).orElseThrow();
            return new EntryResult(e, true);
        }
        if (a.getStatus() == Types.ApptStatus.CANCELLED) {
            throw BizException.conflict("APPOINTMENT_CANCELLED", "预约已取消，不能计入靠泊");
        }
        RateCard rate = rateFor(a);
        a.setBerthCompleted(true);
        a.setBerthCompletedAt(LocalDateTime.now());
        a.setResourceReleased(true);
        a.setResourceReleasedAt(LocalDateTime.now());
        appointmentRepo.save(a);
        BillingEntry e = emit(a.getVoyageId(), a.getId(), Types.BillingEntryType.BERTH, money(rate.getBerthFee()),
                BigDecimal.ONE, rate.getBerthFee(), rate, "已完成靠泊 " + a.getAppointmentNo(),
                a.getAppointmentNo(), "BERTH:" + a.getId(), actor);
        return new EntryResult(e, false);
    }

    /** 实际过磅批次：每个批次收一次过磅费（batchNo 幂等） */
    @Transactional
    public WeighBatch recordWeighBatch(String appointmentNo, String batchNo, BigDecimal weightKg,
                                       String ticketNo, LocalDateTime weighedAt, String actor) {
        Appointment a = loadAppointment(appointmentNo);
        var existing = batchRepo.findByAppointmentIdAndBatchNo(a.getId(), batchNo);
        if (existing.isPresent()) {
            return existing.get();
        }
        if (a.getStatus() == Types.ApptStatus.CANCELLED) {
            throw BizException.conflict("APPOINTMENT_CANCELLED", "预约已取消，不得再登记过磅批次");
        }
        if (weightKg == null || weightKg.signum() < 0) {
            throw BizException.badRequest("过磅重量不得为负");
        }
        RateCard rate = rateFor(a);
        WeighBatch batch = new WeighBatch();
        batch.setAppointmentId(a.getId());
        batch.setVoyageId(a.getVoyageId());
        batch.setBatchNo(batchNo);
        batch.setWeightKg(weightKg);
        batch.setTicketNo(ticketNo);
        batch.setWeighedAt(weighedAt != null ? weighedAt : LocalDateTime.now());
        batchRepo.save(batch);
        emit(a.getVoyageId(), a.getId(), Types.BillingEntryType.WEIGH_BATCH, money(rate.getWeighFee()),
                BigDecimal.ONE, rate.getWeighFee(), rate,
                "过磅批次 " + batchNo + (ticketNo != null ? "（票据 " + ticketNo + "）" : ""),
                batchNo, "WEIGH_BATCH:" + a.getId() + ":" + batchNo, actor);
        return batch;
    }

    /** 冷藏入库：登记入库时刻与重量，出库时计费 */
    @Transactional
    public ColdStorageSession coldIn(String appointmentNo, BigDecimal weightKg, LocalDateTime inAt, String actor) {
        Appointment a = loadAppointment(appointmentNo);
        if (a.getStatus() == Types.ApptStatus.CANCELLED) {
            throw BizException.conflict("APPOINTMENT_CANCELLED", "预约已取消，不得再办理冷藏入库");
        }
        if (weightKg == null || weightKg.signum() <= 0) {
            throw BizException.badRequest("冷藏重量必须为正数");
        }
        ColdStorageSession s = new ColdStorageSession();
        s.setAppointmentId(a.getId());
        s.setVoyageId(a.getVoyageId());
        s.setWeightKg(weightKg);
        s.setInAt(inAt != null ? inAt : LocalDateTime.now());
        s.setStatus("IN_STORAGE");
        return coldRepo.save(s);
    }

    /** 冷藏出库：按开始后每个 24 小时段向上取整，计冷藏费 */
    @Transactional
    public ColdStorageSession coldOut(Long sessionId, LocalDateTime outAt, String actor) {
        ColdStorageSession s = coldRepo.findById(sessionId)
                .orElseThrow(() -> BizException.notFound("冷藏记录不存在: " + sessionId));
        if ("OUT".equals(s.getStatus())) {
            return s;
        }
        LocalDateTime out = outAt != null ? outAt : LocalDateTime.now();
        if (out.isBefore(s.getInAt())) {
            throw BizException.badRequest("出库时间不得早于入库时间");
        }
        Appointment a = appointmentRepo.findById(s.getAppointmentId()).orElseThrow();
        RateCard rate = rateFor(a);
        int segments = coldSegments(s.getInAt(), out);
        BigDecimal tons = s.getWeightKg().divide(new BigDecimal("1000"), 6, RoundingMode.HALF_UP);
        BigDecimal fee = money(tons.multiply(new BigDecimal(segments)).multiply(rate.getColdPerTonDay()));
        s.setOutAt(out);
        s.setSegments(segments);
        s.setFee(fee);
        s.setStatus("OUT");
        coldRepo.save(s);
        emit(s.getVoyageId(), s.getAppointmentId(), Types.BillingEntryType.COLD_STORAGE, fee,
                new BigDecimal(segments), rate.getColdPerTonDay(), rate,
                "冷藏 " + s.getWeightKg() + "kg × " + segments + " 个 24 小时段",
                "COLD-" + s.getId(), "COLD_STORAGE:" + s.getId(), actor);
        return s;
    }

    static int coldSegments(LocalDateTime in, LocalDateTime out) {
        long minutes = Duration.between(in, out).toMinutes();
        if (minutes <= 0) {
            return 0;
        }
        return (int) ((minutes + 1439) / 1440);
    }

    // ---------------- 取消责任与押金 ----------------

    /** 取消预约：区分船东取消 / 港方闭港 / 未到港爽约，确定责任并处理押金 */
    @Transactional
    public DepositView cancel(String appointmentNo, Types.CancelReason reason, LocalDateTime atTime,
                              String note, String actor) {
        Appointment a = loadAppointment(appointmentNo);
        if (a.getStatus() == Types.ApptStatus.CANCELLED || a.getStatus() == Types.ApptStatus.DONE) {
            return depositView(a); // 幂等：已终态不再重复处理
        }
        if (a.isBerthCompleted()) {
            throw BizException.conflict("BERTH_COMPLETED", "预约已完成靠泊服务，不能按取消处理");
        }
        LocalDateTime at = atTime != null ? atTime : LocalDateTime.now();
        RateCard rate = rateFor(a);

        if (reason == Types.CancelReason.PORT_CLOSURE) {
            a.setCancelLiability(Types.CancelLiability.PORT);
            a.setCancelReason(Types.CancelReason.PORT_CLOSURE);
            // 港方闭港：资源不归船东占用，直接确认释放并退回押金
            a.setResourceReleased(true);
            a.setResourceReleasedAt(at);
        } else if (reason == Types.CancelReason.NO_SHOW) {
            a.setCancelLiability(Types.CancelLiability.OWNER);
            a.setCancelReason(Types.CancelReason.NO_SHOW);
            a.setNoShow(true);
            emitNoShowFee(a, rate, actor);
        } else {
            a.setCancelReason(Types.CancelReason.OWNER_CANCEL);
            boolean early = isEarlyCancel(a, at, rate.getCancelCutoffHours());
            if (early) {
                a.setCancelLiability(Types.CancelLiability.NONE);
            } else {
                a.setCancelLiability(Types.CancelLiability.OWNER);
                emitNoShowFee(a, rate, actor);
            }
        }
        a.setStatus(Types.ApptStatus.CANCELLED);
        a.setCancelledAt(at);
        appointmentRepo.save(a);
        notificationRepo.save(new Notification(a.getId(), a.getVoyageId(), Types.NotificationType.CANCELLED,
                "预约 " + a.getAppointmentNo() + " 已取消（" + a.getCancelReason() + "，责任 "
                        + a.getCancelLiability() + "）" + (note != null ? "：" + note : "")));
        // 港方闭港资源不归船东占用，已确认释放并退回该预约押金；
        // 船东取消/爽约的押金待调度确认资源释放后（release）再结算，退押金不得早于资源释放
        if (a.getCancelLiability() == Types.CancelLiability.PORT) {
            settleDeposit(a, actor);
        }
        return depositView(a);
    }

    /** 调度确认资源已释放；资源未确认释放前不得退款 */
    @Transactional
    public DepositView release(String appointmentNo, String actor) {
        Appointment a = loadAppointment(appointmentNo);
        if (!a.isResourceReleased()) {
            a.setResourceReleased(true);
            a.setResourceReleasedAt(LocalDateTime.now());
            appointmentRepo.save(a);
        }
        // 仅已取消（爽约/取消）的预约在释放后结算押金；服务中/已完成由终账统一结算
        if (a.getStatus() == Types.ApptStatus.CANCELLED) {
            settleDeposit(a, actor);
        }
        return depositView(a);
    }

    private boolean isEarlyCancel(Appointment a, LocalDateTime at, int cutoffHours) {
        LocalDateTime start = a.getSlotStart() != null ? a.getSlotStart()
                : a.getRequestedStart() != null ? a.getRequestedStart() : a.getPlannedArrival();
        if (start == null) {
            return true; // 无确定时段，视为提前取消
        }
        return !at.isAfter(start.minusHours(cutoffHours));
    }

    private void emitNoShowFee(Appointment a, RateCard rate, String actor) {
        emit(a.getVoyageId(), a.getId(), Types.BillingEntryType.NO_SHOW_FEE, money(rate.getNoShowFee()),
                BigDecimal.ONE, rate.getNoShowFee(), rate,
                "爽约/临近取消违约金（预约 " + a.getAppointmentNo() + "）",
                a.getAppointmentNo(), "NO_SHOW_FEE:" + a.getId(), actor);
    }

    /**
     * 结清该预约押金：抵扣已发生的服务/违约金，余额退回。资源未释放则挂起不退款。
     * 押金抵扣额 = 押金 − 已退，账单据此计算，绝不重复抵扣。
     */
    private void settleDeposit(Appointment a, String actor) {
        if (a.getDepositStatus() != Types.DepositStatus.HELD) {
            return;
        }
        if (!a.isResourceReleased()) {
            return; // 资源未确认释放，不得退款
        }
        BigDecimal held = a.getDepositAmount() != null ? a.getDepositAmount() : BigDecimal.ZERO;
        BigDecimal charges = chargesOfAppointment(a.getId());
        BigDecimal refund = held.subtract(charges).max(BigDecimal.ZERO);
        BigDecimal retained = held.subtract(refund);
        if (refund.signum() > 0) {
            emit(a.getVoyageId(), a.getId(), Types.BillingEntryType.DEPOSIT_REFUND, money(refund), null, null,
                    rateFor(a), "预约 " + a.getAppointmentNo() + " 押金退回（抵扣 " + money(retained) + "）",
                    a.getAppointmentNo(), "DEPOSIT_REFUND:" + a.getId(), actor);
        }
        a.setDepositRefundedAmount(money(refund));
        a.setDepositRetainedAmount(money(retained));
        a.setDepositAppliedAmount(money(retained));
        a.setDepositStatus(Types.DepositStatus.SETTLED);
        appointmentRepo.save(a);
    }

    private BigDecimal chargesOfAppointment(Long appointmentId) {
        BigDecimal sum = BigDecimal.ZERO;
        for (BillingEntry e : entryRepo.findByAppointmentIdOrderByCreatedAtAscIdAsc(appointmentId)) {
            sum = sum.add(chargeEffect(e));
        }
        return money(sum);
    }

    // ---------------- 账单 ----------------

    /** 出账/重发账单：每次生成一个不可变版本；FINAL 与 INCREMENTAL 由同一账项推导，最终数一致 */
    @Transactional
    public BillView issueBill(String voyageNo, Types.BillMode mode, String note, String actor) {
        Voyage voyage = voyageRepo.findByVoyageNo(voyageNo)
                .orElseThrow(() -> BizException.notFound("航次不存在: " + voyageNo));

        List<Appointment> appts = appointmentRepo.findByVoyageId(voyage.getId());
        if (mode == Types.BillMode.FINAL) {
            // 终账前结算所有已确认释放的押金：抵扣全部已发生费用，余额退回（只结算一次）
            for (Appointment a : appts) {
                if (a.getDepositStatus() == Types.DepositStatus.HELD && a.isResourceReleased()) {
                    settleDeposit(a, actor);
                }
            }
        }
        // 资源未确认释放的预约押金不得结算/退款；终账时账未稳定不得出账
        List<Appointment> unreleased = appts.stream()
                .filter(a -> a.getDepositStatus() == Types.DepositStatus.HELD && !a.isResourceReleased())
                .toList();
        if (!unreleased.isEmpty() && mode == Types.BillMode.FINAL) {
            throw BizException.conflict("RESOURCE_NOT_RELEASED",
                    "预约 " + unreleased.get(0).getAppointmentNo() + " 资源未确认释放，押金不得结算，暂不能出终账");
        }

        Bill bill = billRepo.findByVoyageId(voyage.getId()).orElseGet(() -> {
            Bill b = new Bill();
            b.setBillNo("BILL-" + PermitService.shortId());
            b.setVoyageId(voyage.getId());
            b.setMode(mode);
            b.setStatus(Types.BillStatus.PROVISIONAL);
            b.setRateVersion(activeRate().getVersion());
            return billRepo.save(b);
        });
        if (bill.getStatus() == Types.BillStatus.FINAL) {
            throw BizException.conflict("BILL_FINALIZED", "账单已终版，不得再追加或重发");
        }
        if (mode == Types.BillMode.FINAL) {
            bill.setMode(Types.BillMode.FINAL);
            bill.setStatus(Types.BillStatus.FINAL);
        }
        int nextVersion = bill.getCurrentVersion() + 1;
        bill.setCurrentVersion(nextVersion);
        bill.setUpdatedAt(LocalDateTime.now());
        billRepo.save(bill);

        List<BillingEntry> entries = entryRepo.findByVoyageIdOrderByCreatedAtAscIdAsc(voyage.getId());
        BigDecimal charges = BigDecimal.ZERO;
        BigDecimal held = BigDecimal.ZERO;
        BigDecimal refunded = BigDecimal.ZERO;
        Long watermark = null;
        Map<Long, BillingEntry> byId = new HashMap<>();
        for (BillingEntry e : entries) {
            byId.put(e.getId(), e);
            watermark = e.getId();
            Types.BillingEntryType bucket = e.getEntryType() == Types.BillingEntryType.REVERSAL
                    ? reversedType(e, byId) : e.getEntryType();
            switch (bucket) {
                case BERTH, WEIGH_BATCH, COLD_STORAGE, NO_SHOW_FEE -> charges = charges.add(chargeEffect(e));
                case DEPOSIT_HELD -> held = held.add(e.getAmount());
                case DEPOSIT_REFUND -> refunded = refunded.add(e.getAmount());
                default -> { }
            }
        }
        charges = money(charges);
        held = money(held);
        refunded = money(refunded);
        BigDecimal applied = money(held.subtract(refunded));
        BigDecimal net = money(charges.subtract(applied));

        BillVersion version = new BillVersion();
        version.setBillId(bill.getId());
        version.setVersionNo(nextVersion);
        version.setMode(mode);
        version.setStatus(bill.getStatus());
        version.setRateVersion(bill.getRateVersion());
        version.setTotalCharges(charges);
        version.setDepositHeld(held);
        version.setDepositApplied(applied);
        version.setDepositRefunded(refunded);
        version.setNetReceivable(net);
        version.setEntryWatermark(watermark);
        version.setNote(note != null ? note : (mode == Types.BillMode.FINAL
                ? "航次全部服务结束后的最终总账" : "服务分段出账（可后续追加并重发）"));
        versionRepo.save(version);

        List<BillLine> lines = new ArrayList<>();
        for (BillingEntry e : entries) {
            BillLine line = new BillLine();
            line.setBillVersionId(version.getId());
            line.setAppointmentId(e.getAppointmentId());
            line.setLineType(e.getEntryType());
            line.setDescription(e.getDescription());
            line.setAmount(money(e.getAmount()));
            line.setQuantity(e.getQuantity());
            line.setUnitRate(e.getUnitRate());
            line.setRateVersion(e.getRateVersion());
            line.setBillingEntryId(e.getId());
            lineRepo.save(line);
            lines.add(line);
        }

        appointmentRepo.findByVoyageId(voyage.getId()).stream()
                .max(Comparator.comparing(Appointment::getId))
                .ifPresent(latest -> notificationRepo.save(new Notification(
                        latest.getId(), voyage.getId(), Types.NotificationType.BILL_ISSUED,
                        "航次 " + voyageNo + " 账单 " + bill.getBillNo() + " 第 " + nextVersion + " 版（" + mode
                                + "）：应收 " + net + " 元，押金抵扣 " + applied + " 元")));
        return buildBillView(bill, version, lines);
    }

    private Types.BillingEntryType reversedType(BillingEntry reversal, Map<Long, BillingEntry> byId) {
        if (reversal.getReversesEntryId() == null) {
            return Types.BillingEntryType.REVERSAL;
        }
        BillingEntry orig = byId.get(reversal.getReversesEntryId());
        return orig != null ? orig.getEntryType() : Types.BillingEntryType.REVERSAL;
    }

    /** 账项对该类型桶的净影响（冲销按被冲销项的类型反向计入） */
    private BigDecimal chargeEffect(BillingEntry e) {
        if (e.getEntryType() == Types.BillingEntryType.REVERSAL) {
            if (e.getReversesEntryId() == null) {
                return BigDecimal.ZERO;
            }
            BillingEntry orig = entryRepo.findById(e.getReversesEntryId()).orElse(null);
            if (orig == null) {
                return BigDecimal.ZERO;
            }
            return switch (orig.getEntryType()) {
                case BERTH, WEIGH_BATCH, COLD_STORAGE, NO_SHOW_FEE, DEPOSIT_HELD, DEPOSIT_REFUND -> e.getAmount();
                default -> BigDecimal.ZERO;
            };
        }
        return switch (e.getEntryType()) {
            case BERTH, WEIGH_BATCH, COLD_STORAGE, NO_SHOW_FEE -> e.getAmount();
            default -> BigDecimal.ZERO;
        };
    }

    /** 差错更正：只追加冲销账项，绝不修改原账项 */
    @Transactional
    public EntryResult correct(Long entryId, BigDecimal correctedAmount, String reason, String actor) {
        BillingEntry orig = entryRepo.findById(entryId)
                .orElseThrow(() -> BizException.notFound("计费账项不存在: " + entryId));
        if (correctedAmount == null) {
            throw BizException.badRequest("更正后的金额不得为空");
        }
        String key = "REVERSAL:" + entryId;
        var existing = entryRepo.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return new EntryResult(existing.get(), true);
        }
        BigDecimal delta = money(correctedAmount.subtract(orig.getAmount()));
        BillingEntry rev = new BillingEntry();
        rev.setVoyageId(orig.getVoyageId());
        rev.setAppointmentId(orig.getAppointmentId());
        rev.setEntryType(Types.BillingEntryType.REVERSAL);
        rev.setAmount(delta);
        rev.setRateCardId(orig.getRateCardId());
        rev.setRateVersion(orig.getRateVersion());
        rev.setDescription("差错更正（原账项 #" + entryId + " 更正为 " + money(correctedAmount) + "）："
                + (reason != null ? reason : ""));
        rev.setReference(orig.getReference());
        rev.setReversesEntryId(entryId);
        rev.setIdempotencyKey(key);
        rev.setCreatedBy(actor);
        entryRepo.save(rev);
        return new EntryResult(rev, false);
    }

    // ---------------- 外部回执（幂等不重复扣退） ----------------

    @Transactional
    public BillingReceipt recordReceipt(String receiptNo, String voyageNo, Types.ReceiptKind kind,
                                        BigDecimal amount, String note) {
        var existing = receiptRepo.findByReceiptNo(receiptNo);
        if (existing.isPresent()) {
            return existing.get();
        }
        if (amount == null || amount.signum() <= 0) {
            throw BizException.badRequest("回执金额必须为正数");
        }
        Voyage voyage = voyageRepo.findByVoyageNo(voyageNo)
                .orElseThrow(() -> BizException.notFound("航次不存在: " + voyageNo));
        Bill bill = billRepo.findByVoyageId(voyage.getId()).orElse(null);
        BillingReceipt r = new BillingReceipt();
        r.setReceiptNo(receiptNo);
        r.setVoyageId(voyage.getId());
        r.setBillId(bill != null ? bill.getId() : null);
        r.setKind(kind);
        r.setAmount(money(amount));
        r.setStatus("RECORDED");
        r.setNote(note);
        return receiptRepo.save(r);
    }

    // ---------------- 查询与回放 ----------------

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public BillView getBill(String voyageNo) {
        Voyage voyage = voyageRepo.findByVoyageNo(voyageNo)
                .orElseThrow(() -> BizException.notFound("航次不存在: " + voyageNo));
        Bill bill = billRepo.findByVoyageId(voyage.getId())
                .orElseThrow(() -> BizException.notFound("航次尚未出账: " + voyageNo));
        BillVersion version = versionRepo.findFirstByBillIdOrderByVersionNoDesc(bill.getId()).orElseThrow();
        List<BillLine> lines = lineRepo.findByBillVersionIdOrderByIdAsc(version.getId());
        return buildBillView(bill, version, lines);
    }

    private BillView buildBillView(Bill bill, BillVersion version, List<BillLine> lines) {
        List<BillingReceipt> receipts = receiptRepo.findByVoyageIdOrderByIdAsc(bill.getVoyageId());
        BigDecimal paid = receipts.stream().filter(r -> r.getKind() == Types.ReceiptKind.PAY)
                .map(BillingReceipt::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal refunded = receipts.stream().filter(r -> r.getKind() == Types.ReceiptKind.REFUND)
                .map(BillingReceipt::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal outstanding = money(version.getNetReceivable().subtract(paid).add(refunded));
        List<BillVersion> versions = versionRepo.findByBillIdOrderByVersionNoAsc(bill.getId());
        return new BillView(bill.getBillNo(), bill.getVoyageId(), bill.getMode().name(), bill.getStatus().name(),
                bill.getCurrentVersion(), version, lines, versions,
                version.getTotalCharges(), version.getDepositHeld(), version.getDepositApplied(),
                version.getDepositRefunded(), version.getNetReceivable(),
                money(paid), money(refunded), outstanding);
    }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public List<BillingEntry> entriesOf(String voyageNo) {
        Voyage voyage = voyageRepo.findByVoyageNo(voyageNo)
                .orElseThrow(() -> BizException.notFound("航次不存在: " + voyageNo));
        return entryRepo.findByVoyageIdOrderByCreatedAtAscIdAsc(voyage.getId());
    }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public List<DepositView> depositsOf(String voyageNo) {
        Voyage voyage = voyageRepo.findByVoyageNo(voyageNo)
                .orElseThrow(() -> BizException.notFound("航次不存在: " + voyageNo));
        return appointmentRepo.findByVoyageId(voyage.getId()).stream().map(this::depositView).toList();
    }

    /**
     * 下一预约资格：仅船东责任的未结清取消（爽约/临近取消）阻断；港方闭港不得误记为船东违约。
     */
    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public Eligibility eligibility(String voyageNo) {
        Voyage voyage = voyageRepo.findByVoyageNo(voyageNo)
                .orElseThrow(() -> BizException.notFound("航次不存在: " + voyageNo));
        List<String> reasons = new ArrayList<>();
        List<Long> voyageIds = voyageRepo.findByVesselId(voyage.getVesselId()).stream()
                .map(Voyage::getId).toList();
        for (Long vid : voyageIds) {
            for (Appointment a : appointmentRepo.findByVoyageId(vid)) {
                if (a.getCancelLiability() == Types.CancelLiability.OWNER
                        && a.getDepositStatus() != Types.DepositStatus.SETTLED) {
                    reasons.add("存在船东责任未结清取消 " + a.getAppointmentNo() + "（" + a.getCancelReason() + "）");
                }
            }
        }
        return new Eligibility(reasons.isEmpty(), reasons);
    }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public ReplayResult replay(String voyageNo) {
        Voyage voyage = voyageRepo.findByVoyageNo(voyageNo)
                .orElseThrow(() -> BizException.notFound("航次不存在: " + voyageNo));
        List<BillingEntry> entries = entryRepo.findByVoyageIdOrderByCreatedAtAscIdAsc(voyage.getId());
        List<Appointment> appts = appointmentRepo.findByVoyageId(voyage.getId());
        List<DepositView> deposits = appts.stream().map(this::depositView).toList();
        List<WeighBatch> batches = batchRepo.findByVoyageIdOrderByIdAsc(voyage.getId());
        List<ColdStorageSession> colds = coldRepo.findByVoyageIdOrderByIdAsc(voyage.getId());
        List<BillingReceipt> receipts = receiptRepo.findByVoyageIdOrderByIdAsc(voyage.getId());

        BigDecimal charges = BigDecimal.ZERO;
        BigDecimal held = BigDecimal.ZERO;
        BigDecimal refunded = BigDecimal.ZERO;
        Set<String> keys = new HashSet<>();
        boolean appendOnly = true;
        boolean noDuplicates = true;
        boolean refundsGated = true;
        Map<Long, BillingEntry> byId = new HashMap<>();
        for (BillingEntry e : entries) {
            byId.put(e.getId(), e);
        }
        for (BillingEntry e : entries) {
            if (e.getIdempotencyKey() != null && !keys.add(e.getIdempotencyKey())) {
                noDuplicates = false; // 同一业务事实被重复记账
            }
            Types.BillingEntryType bucket = e.getEntryType() == Types.BillingEntryType.REVERSAL
                    ? reversedType(e, byId) : e.getEntryType();
            if (e.getEntryType() == Types.BillingEntryType.REVERSAL
                    && (e.getReversesEntryId() == null || !byId.containsKey(e.getReversesEntryId()))) {
                appendOnly = false; // 冲销必须指向本航次真实存在的账项，且原账项从未被修改
            }
            switch (bucket) {
                case BERTH, WEIGH_BATCH, COLD_STORAGE, NO_SHOW_FEE -> charges = charges.add(chargeEffect(e));
                case DEPOSIT_HELD -> held = held.add(e.getAmount());
                case DEPOSIT_REFUND -> refunded = refunded.add(e.getAmount());
                default -> { }
            }
            if (e.getEntryType() == Types.BillingEntryType.DEPOSIT_REFUND) {
                Appointment a = e.getAppointmentId() != null
                        ? appts.stream().filter(x -> x.getId().equals(e.getAppointmentId())).findFirst().orElse(null)
                        : null;
                if (a == null || !a.isResourceReleased()) {
                    refundsGated = false; // 退款必须发生在资源确认释放之后
                }
            }
        }
        // 各预约押金自洽：结清时抵扣 = 收取 − 退回
        boolean depositsConsistent = true;
        for (Appointment a : appts) {
            if (a.getDepositStatus() == Types.DepositStatus.SETTLED) {
                BigDecimal applied = a.getDepositAmount().subtract(a.getDepositRefundedAmount());
                if (applied.compareTo(a.getDepositAppliedAmount()) != 0) {
                    depositsConsistent = false;
                }
            }
        }
        charges = money(charges);
        held = money(held);
        refunded = money(refunded);
        BigDecimal net = money(charges.subtract(held.subtract(refunded)));

        BillView bill = null;
        var billOpt = billRepo.findByVoyageId(voyage.getId());
        if (billOpt.isPresent()) {
            Bill b = billOpt.get();
            var v = versionRepo.findFirstByBillIdOrderByVersionNoDesc(b.getId()).orElse(null);
            if (v != null) {
                bill = buildBillView(b, v, lineRepo.findByBillVersionIdOrderByIdAsc(v.getId()));
            }
        }
        return new ReplayResult(voyage, deposits, entries, batches, colds, receipts, bill,
                appendOnly, depositsConsistent, noDuplicates, refundsGated, charges, net, refunded);
    }

    private Appointment loadAppointment(String appointmentNo) {
        return appointmentRepo.findByAppointmentNo(appointmentNo)
                .orElseThrow(() -> BizException.notFound("预约不存在: " + appointmentNo));
    }

    private RateCard rateFor(Appointment a) {
        if (a.getRateCardId() != null) {
            var rc = rateCardRepo.findById(a.getRateCardId());
            if (rc.isPresent()) {
                return rc.get();
            }
        }
        return activeRate();
    }

    private BillingEntry emit(Long voyageId, Long appointmentId, Types.BillingEntryType type, BigDecimal amount,
                              BigDecimal qty, BigDecimal unitRate, RateCard rate, String description,
                              String reference, String key, String actor) {
        var existing = entryRepo.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return existing.get();
        }
        BillingEntry e = new BillingEntry();
        e.setVoyageId(voyageId);
        e.setAppointmentId(appointmentId);
        e.setEntryType(type);
        e.setAmount(money(amount));
        e.setQuantity(qty);
        e.setUnitRate(unitRate);
        if (rate != null) {
            e.setRateCardId(rate.getId());
            e.setRateVersion(rate.getVersion());
        }
        e.setDescription(description);
        e.setReference(reference);
        e.setIdempotencyKey(key);
        e.setCreatedBy(actor);
        return entryRepo.save(e);
    }

    private DepositView depositView(Appointment a) {
        return new DepositView(a.getId(), a.getAppointmentNo(), a.getDepositStatus().name(),
                a.getCancelLiability().name(), a.getCancelReason() != null ? a.getCancelReason().name() : null,
                a.isNoShow(), a.getDepositAmount(), a.getDepositAppliedAmount(), a.getDepositRefundedAmount(),
                a.getDepositRetainedAmount(), a.isResourceReleased(), a.isBerthCompleted());
    }

    private static BigDecimal money(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }
}
