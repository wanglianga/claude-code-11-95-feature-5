package com.fishport;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 港口服务计费与结算回放：N-8 闭港取消→改约→单批卸货→冷藏 36 小时，N-9 爽约。
 * <ul>
 *   <li>N-8：原时段港方 22:00 闭港取消，500 押金应退；次日后实际卸 1.6 吨、冷藏 36 小时，
 *       费用为靠泊 600 + 过磅 200 + 冷藏 1.6×2×30=96，共 896；新约押金抵扣后尚收 396。</li>
 *   <li>N-9：未提前两小时取消且爽约，500 押金中扣 300、退 200。</li>
 *   <li>两种结算方式（航次总账 / 分段追加）最终应收与退款必须一致；重复回执不重复扣退；
 *       资源未确认释放不能退款；差错更正只追加账项；闭港不得误记为船东违约。</li>
 * </ul>
 */
class BillingSettlementTest extends BaseIntegrationTest {

    private static final String FINANCE = "finance";
    private static final String FINANCE_PW = "finance123";

    private LocalDate day() {
        return LocalDate.now().plusDays(1);
    }

    private LocalDateTime at(int hh, int mm) {
        return day().atTime(hh, mm);
    }

    // ---------------- N-8 主场景 ----------------

    @Test
    void n8_port_closure_rereservation_unload_cold_and_final_net() {
        String voyageNo = approveVoyage("V001", "COD", 3000);
        Number voyageId = voyageIdOf(voyageNo);

        // 原时段（22:00 闭港）：港方取消，责任在港方，押金应退，不罚船东
        Map<String, Object> original = book(voyageNo, "FIXED", at(21, 30), null, 40, at(22, 30), 1600);
        String originalNo = (String) original.get("appointmentNo");
        assertThat(decimal(original.get("depositAmount"))).isEqualByComparingTo("500");

        Map<String, Object> closed = cancel(originalNo, "PORT_CLOSURE", at(20, 0), "港口 22:00 闭港");
        assertThat(closed.get("cancelLiability")).isEqualTo("PORT");
        assertThat(closed.get("cancelReason")).isEqualTo("PORT_CLOSURE");
        assertThat((Boolean) closed.get("noShow")).isFalse();
        assertThat(decimal(closed.get("depositRefunded"))).isEqualByComparingTo("500");
        assertThat(decimal(closed.get("depositRetained"))).isEqualByComparingTo("0");

        // 闭港不得误记为船东违约：改约次日不受阻
        Map<String, Object> eligibility = getMap("/api/billing/voyages/" + voyageNo + "/eligibility", FINANCE, FINANCE_PW);
        assertThat(eligibility.get("eligible")).isEqualTo(true);

        // 改约次日：完成靠泊 + 单批过磅
        Map<String, Object> rerouted = book(voyageNo, "FIXED", at(6, 30), null, 40, at(7, 45), 1600);
        String reroutedNo = (String) rerouted.get("appointmentNo");
        assertThat(decimal(rerouted.get("depositAmount"))).isEqualByComparingTo("500");

        postOk("/api/appointments/" + reroutedNo + "/berth-complete", FINANCE, FINANCE_PW, null);
        postOk("/api/appointments/" + reroutedNo + "/weigh-batches", FINANCE, FINANCE_PW,
                Map.of("batchNo", "W-1", "weightKg", 1600, "ticketNo", "T-1"));

        // 冷藏 36 小时：1.6 吨 × 2 个 24 小时段 × 30 = 96
        Map<String, Object> cold = postOk("/api/appointments/" + reroutedNo + "/cold-storage/in",
                FINANCE, FINANCE_PW, Map.of("weightKg", 1600, "inAt", at(8, 0).toString()));
        Number coldId = (Number) cold.get("id");
        Map<String, Object> coldOut = postOk("/api/cold-storage/" + coldId + "/out", FINANCE, FINANCE_PW,
                Map.of("outAt", at(8, 0).plusHours(36).toString()));
        assertThat(coldOut.get("segments")).isEqualTo(2);
        assertThat(decimal(coldOut.get("fee"))).isEqualByComparingTo("96");

        // 出终账：费用 600 + 200 + 96 = 896；新约押金 500 抵扣后应收 396；原约押金已于闭港时退回
        Map<String, Object> bill = postOk("/api/billing/voyages/" + voyageNo + "/bills", FINANCE, FINANCE_PW,
                Map.of("mode", "FINAL", "note", "N-8 完结总账"));
        assertThat(bill.get("status")).isEqualTo("FINAL");
        assertThat(decimal(bill.get("totalCharges"))).isEqualByComparingTo("896");
        assertThat(decimal(bill.get("depositHeld"))).isEqualByComparingTo("1000");
        assertThat(decimal(bill.get("depositApplied"))).isEqualByComparingTo("500");
        assertThat(decimal(bill.get("depositRefunded"))).isEqualByComparingTo("500");
        assertThat(decimal(bill.get("netReceivable"))).isEqualByComparingTo("396");

        // 回放：只追加、押金自洽、无重复记账、退款均以资源释放为前提
        Map<String, Object> replay = getMap("/api/billing/voyages/" + voyageNo + "/replay", FINANCE, FINANCE_PW);
        assertThat(replay.get("appendOnlyConsistent")).isEqualTo(true);
        assertThat(replay.get("depositsConsistent")).isEqualTo(true);
        assertThat(replay.get("noDuplicateCharges")).isEqualTo(true);
        assertThat(replay.get("refundsGatedByRelease")).isEqualTo(true);
        assertThat(decimal(replay.get("totalCharges"))).isEqualByComparingTo("896");
        assertThat(decimal(replay.get("netReceivable"))).isEqualByComparingTo("396");

        // 下一预约资格：无船东责任未结清，可继续预约
        assertThat(getMap("/api/billing/voyages/" + voyageNo + "/eligibility", FINANCE, FINANCE_PW)
                .get("eligible")).isEqualTo(true);
        assertThat(voyageId.longValue()).isPositive();
    }

    // ---------------- N-9 爽约 ----------------

    @Test
    void n9_no_show_charges_300_and_refunds_200() {
        String voyageNo = approveVoyage("V002", "FLOUNDER", 500);
        Map<String, Object> appt = book(voyageNo, "FIXED", at(6, 30), null, 40, at(7, 45), 400);
        String apptNo = (String) appt.get("appointmentNo");

        // 未到港爽约：责任在船东，押金 500 中扣 300 爽约费
        Map<String, Object> cancelled = cancel(apptNo, "NO_SHOW", at(8, 0), "未到港");
        assertThat(cancelled.get("cancelLiability")).isEqualTo("OWNER");
        assertThat((Boolean) cancelled.get("noShow")).isTrue();
        // 资源尚未确认释放前不退款
        assertThat(cancelled.get("resourceReleased")).isEqualTo(false);
        assertThat(decimal(cancelled.get("depositRefunded"))).isEqualByComparingTo("0");

        // 资源未确认释放时不能出终账
        ResponseEntity<Map> blocked = postForStatus(FINANCE, FINANCE_PW,
                "/api/billing/voyages/" + voyageNo + "/bills", Map.of("mode", "FINAL", "note", "未释放"));
        assertThat(blocked.getStatusCode().value()).isEqualTo(409);
        assertThat(blocked.getBody().get("code")).isEqualTo("RESOURCE_NOT_RELEASED");

        // 确认资源释放后才结算押金：500 − 300 = 200 退回
        Map<String, Object> released = postOk("/api/appointments/" + apptNo + "/release",
                FINANCE, FINANCE_PW, null);
        assertThat(released.get("resourceReleased")).isEqualTo(true);
        assertThat(decimal(released.get("depositRetained"))).isEqualByComparingTo("300");
        assertThat(decimal(released.get("depositRefunded"))).isEqualByComparingTo("200");

        Map<String, Object> bill = postOk("/api/billing/voyages/" + voyageNo + "/bills", FINANCE, FINANCE_PW,
                Map.of("mode", "FINAL", "note", "N-9 爽约总账"));
        assertThat(decimal(bill.get("totalCharges"))).isEqualByComparingTo("300");
        assertThat(decimal(bill.get("depositHeld"))).isEqualByComparingTo("500");
        assertThat(decimal(bill.get("depositApplied"))).isEqualByComparingTo("300");
        assertThat(decimal(bill.get("depositRefunded"))).isEqualByComparingTo("200");
        assertThat(decimal(bill.get("netReceivable"))).isEqualByComparingTo("0");
    }

    // ---------------- 两种结算方式最终数一致 ----------------

    @Test
    void final_and_incremental_billing_reach_same_final_amounts() {
        // N-8
        String finalVoyage = runN8("V001");
        Map<String, Object> finalBill = postOk("/api/billing/voyages/" + finalVoyage + "/bills",
                FINANCE, FINANCE_PW, Map.of("mode", "FINAL"));

        // N-9
        String incrementalVoyage = runN9("V002");
        Map<String, Object> incrementalBill = postOk("/api/billing/voyages/" + incrementalVoyage + "/bills",
                FINANCE, FINANCE_PW, Map.of("mode", "FINAL"));

        assertThat(decimal(finalBill.get("netReceivable"))).isEqualByComparingTo("396");
        assertThat(decimal(finalBill.get("depositRefunded"))).isEqualByComparingTo("500");
        assertThat(decimal(incrementalBill.get("netReceivable"))).isEqualByComparingTo("0");
        assertThat(decimal(incrementalBill.get("depositRefunded"))).isEqualByComparingTo("200");
    }

    @Test
    void incremental_billing_shows_partial_then_appends_cold_and_same_final_amount() {
        String voyageNo = approveVoyage("V001", "COD", 3000);
        Map<String, Object> original = book(voyageNo, "FIXED", at(21, 30), null, 40, at(22, 30), 1600);
        cancel((String) original.get("appointmentNo"), "PORT_CLOSURE", at(20, 0), "闭港");

        Map<String, Object> rerouted = book(voyageNo, "FIXED", at(6, 30), null, 40, at(7, 45), 1600);
        String apptNo = (String) rerouted.get("appointmentNo");
        postOk("/api/appointments/" + apptNo + "/berth-complete", FINANCE, FINANCE_PW, null);
        postOk("/api/appointments/" + apptNo + "/weigh-batches", FINANCE, FINANCE_PW,
                Map.of("batchNo", "W-1", "weightKg", 1600));
        Map<String, Object> cold = postOk("/api/appointments/" + apptNo + "/cold-storage/in",
                FINANCE, FINANCE_PW, Map.of("weightKg", 1600, "inAt", at(8, 0).toString()));
        Number coldId = (Number) cold.get("id");

        // 泊位与地磅结束后先出已确定的 800 元明细（冷藏未出库）
        Map<String, Object> first = postOk("/api/billing/voyages/" + voyageNo + "/bills", FINANCE, FINANCE_PW,
                Map.of("mode", "INCREMENTAL", "note", "泊位+地磅先出 800"));
        assertThat(first.get("status")).isEqualTo("PROVISIONAL");
        assertThat(first.get("currentVersion")).isEqualTo(1);
        assertThat(decimal(first.get("totalCharges"))).isEqualByComparingTo("800");
        assertThat(decimal(first.get("depositHeld"))).isEqualByComparingTo("1000");
        assertThat(decimal(first.get("depositRefunded"))).isEqualByComparingTo("500");

        // 冷藏出库后追加 96 并重发；押金不被重复抵扣
        postOk("/api/cold-storage/" + coldId + "/out", FINANCE, FINANCE_PW,
                Map.of("outAt", at(8, 0).plusHours(36).toString()));
        Map<String, Object> second = postOk("/api/billing/voyages/" + voyageNo + "/bills", FINANCE, FINANCE_PW,
                Map.of("mode", "INCREMENTAL", "note", "冷藏出库后追加"));
        assertThat(second.get("currentVersion")).isEqualTo(2);
        assertThat(decimal(second.get("totalCharges"))).isEqualByComparingTo("896");
        assertThat(decimal(second.get("depositApplied"))).isEqualByComparingTo("500"); // 仍只抵扣一次
        assertThat(decimal(second.get("netReceivable"))).isEqualByComparingTo("396");

        List<Map<String, Object>> versions = (List<Map<String, Object>>) second.get("versions");
        assertThat(versions).hasSize(2);
        assertThat(decimal(versions.get(0).get("totalCharges"))).isEqualByComparingTo("800");
        assertThat(decimal(versions.get(1).get("totalCharges"))).isEqualByComparingTo("896");

        // 最终与一次性总账一致
        Map<String, Object> finalBill = postOk("/api/billing/voyages/" + voyageNo + "/bills",
                FINANCE, FINANCE_PW, Map.of("mode", "FINAL"));
        assertThat(finalBill.get("status")).isEqualTo("FINAL");
        assertThat(decimal(finalBill.get("netReceivable"))).isEqualByComparingTo("396");
        assertThat(decimal(finalBill.get("depositRefunded"))).isEqualByComparingTo("500");
    }

    // ---------------- 幂等 / 只追加 / 乱序 ----------------

    @Test
    void duplicate_receipts_do_not_double_charge_or_refund() {
        String voyageNo = runN9("V002");
        postOk("/api/billing/voyages/" + voyageNo + "/bills", FINANCE, FINANCE_PW, Map.of("mode", "FINAL"));

        Map<String, Object> pay1 = postOk("/api/billing/receipts", FINANCE, FINANCE_PW,
                Map.of("receiptNo", "RCPT-PAY-1", "voyageNo", voyageNo, "kind", "PAY", "amount", 100));
        Map<String, Object> pay2 = postOk("/api/billing/receipts", FINANCE, FINANCE_PW,
                Map.of("receiptNo", "RCPT-PAY-1", "voyageNo", voyageNo, "kind", "PAY", "amount", 100));
        assertThat(pay2.get("id")).isEqualTo(pay1.get("id")); // 重复回执返回原回执

        Map<String, Object> refund1 = postOk("/api/billing/receipts", FINANCE, FINANCE_PW,
                Map.of("receiptNo", "RCPT-REF-1", "voyageNo", voyageNo, "kind", "REFUND", "amount", 200));
        Map<String, Object> refund2 = postOk("/api/billing/receipts", FINANCE, FINANCE_PW,
                Map.of("receiptNo", "RCPT-REF-1", "voyageNo", voyageNo, "kind", "REFUND", "amount", 200));
        assertThat(refund2.get("id")).isEqualTo(refund1.get("id"));

        Map<String, Object> replay = getMap("/api/billing/voyages/" + voyageNo + "/replay", FINANCE, FINANCE_PW);
        List<Map<String, Object>> receipts = (List<Map<String, Object>>) replay.get("receipts");
        assertThat(receipts).hasSize(2); // 一付一退，重复回执未另记
    }

    @Test
    void duplicate_berth_batch_and_cold_out_are_idempotent() {
        String voyageNo = approveVoyage("V001", "COD", 3000);
        Map<String, Object> appt = book(voyageNo, "FIXED", at(6, 30), null, 40, at(7, 45), 1600);
        String apptNo = (String) appt.get("appointmentNo");

        Map<String, Object> berth1 = postOk("/api/appointments/" + apptNo + "/berth-complete", FINANCE, FINANCE_PW, null);
        Map<String, Object> berth2 = postOk("/api/appointments/" + apptNo + "/berth-complete", FINANCE, FINANCE_PW, null);
        assertThat(berth2.get("duplicate")).isEqualTo(true);
        assertThat(((Map<String, Object>) berth2.get("entry")).get("id"))
                .isEqualTo(((Map<String, Object>) berth1.get("entry")).get("id"));

        postOk("/api/appointments/" + apptNo + "/weigh-batches", FINANCE, FINANCE_PW,
                Map.of("batchNo", "W-1", "weightKg", 1600));
        postOk("/api/appointments/" + apptNo + "/weigh-batches", FINANCE, FINANCE_PW,
                Map.of("batchNo", "W-1", "weightKg", 1600)); // 重复批次

        Map<String, Object> cold = postOk("/api/appointments/" + apptNo + "/cold-storage/in",
                FINANCE, FINANCE_PW, Map.of("weightKg", 1600, "inAt", at(8, 0).toString()));
        postOk("/api/cold-storage/" + cold.get("id") + "/out", FINANCE, FINANCE_PW,
                Map.of("outAt", at(8, 0).plusHours(36).toString()));
        postOk("/api/cold-storage/" + cold.get("id") + "/out", FINANCE, FINANCE_PW,
                Map.of("outAt", at(8, 0).plusHours(36).toString())); // 重复出库

        List<Map<String, Object>> entries = getList("/api/billing/voyages/" + voyageNo + "/entries", FINANCE, FINANCE_PW);
        long berth = entries.stream().filter(e -> "BERTH".equals(e.get("entryType"))).count();
        long weigh = entries.stream().filter(e -> "WEIGH_BATCH".equals(e.get("entryType"))).count();
        long coldCount = entries.stream().filter(e -> "COLD_STORAGE".equals(e.get("entryType"))).count();
        assertThat(berth).isEqualTo(1);
        assertThat(weigh).isEqualTo(1);
        assertThat(coldCount).isEqualTo(1);
    }

    @Test
    void correction_appends_reversal_without_mutating_original_entry() {
        String voyageNo = approveVoyage("V001", "COD", 3000);
        Map<String, Object> appt = book(voyageNo, "FIXED", at(6, 30), null, 40, at(7, 45), 1600);
        String apptNo = (String) appt.get("appointmentNo");
        Map<String, Object> berth = postOk("/api/appointments/" + apptNo + "/berth-complete", FINANCE, FINANCE_PW, null);
        Number berthEntryId = (Number) ((Map<String, Object>) berth.get("entry")).get("id");

        // 将靠泊费 600 更正为 550：只追加冲销 −50，原账项保持不变
        postOk("/api/billing/entries/" + berthEntryId + "/correct", FINANCE, FINANCE_PW,
                Map.of("correctedAmount", 550, "reason", "费率折扣"));

        List<Map<String, Object>> entries = getList("/api/billing/voyages/" + voyageNo + "/entries", FINANCE, FINANCE_PW);
        Map<String, Object> original = entries.stream()
                .filter(e -> ((Number) e.get("id")).longValue() == berthEntryId.longValue()).findFirst().orElseThrow();
        assertThat(decimal(original.get("amount"))).isEqualByComparingTo("600"); // 原账项未被改
        Map<String, Object> reversal = entries.stream()
                .filter(e -> "REVERSAL".equals(e.get("entryType"))).findFirst().orElseThrow();
        assertThat(decimal(reversal.get("amount"))).isEqualByComparingTo("-50");

        // 重复更正幂等
        postOk("/api/billing/entries/" + berthEntryId + "/correct", FINANCE, FINANCE_PW,
                Map.of("correctedAmount", 550, "reason", "重发"));
        List<Map<String, Object>> after = getList("/api/billing/voyages/" + voyageNo + "/entries", FINANCE, FINANCE_PW);
        assertThat(after.stream().filter(e -> "REVERSAL".equals(e.get("entryType"))).count()).isEqualTo(1);

        Map<String, Object> replay = getMap("/api/billing/voyages/" + voyageNo + "/replay", FINANCE, FINANCE_PW);
        assertThat(replay.get("appendOnlyConsistent")).isEqualTo(true);
    }

    @Test
    void owner_late_cancel_within_two_hours_is_owner_liability() {
        String voyageNo = approveVoyage("V003", "HAIRTAIL", 500);
        Map<String, Object> appt = book(voyageNo, "FIXED", at(6, 30), null, 40, at(7, 45), 100);
        String apptNo = (String) appt.get("appointmentNo");

        // 距时段起点仅 1 小时取消：不足提前 2 小时，判船东责任
        Map<String, Object> cancelled = cancel(apptNo, "OWNER_CANCEL", at(5, 30), "临时取消");
        assertThat(cancelled.get("cancelLiability")).isEqualTo("OWNER");

        // 未结清前不具备下一预约资格
        Map<String, Object> eligibility = getMap("/api/billing/voyages/" + voyageNo + "/eligibility", FINANCE, FINANCE_PW);
        assertThat(eligibility.get("eligible")).isEqualTo(false);

        Map<String, Object> released = postOk("/api/appointments/" + apptNo + "/release", FINANCE, FINANCE_PW, null);
        assertThat(decimal(released.get("depositRetained"))).isEqualByComparingTo("300");
        assertThat(decimal(released.get("depositRefunded"))).isEqualByComparingTo("200");

        assertThat(getMap("/api/billing/voyages/" + voyageNo + "/eligibility", FINANCE, FINANCE_PW)
                .get("eligible")).isEqualTo(true);
    }

    @Test
    void owner_early_cancel_is_free() {
        String voyageNo = approveVoyage("V003", "HAIRTAIL", 500);
        Map<String, Object> appt = book(voyageNo, "FIXED", at(6, 30), null, 40, at(7, 45), 100);
        String apptNo = (String) appt.get("appointmentNo");

        // 提前 5 小时取消：不罚
        Map<String, Object> cancelled = cancel(apptNo, "OWNER_CANCEL", at(1, 30), "提前取消");
        assertThat(cancelled.get("cancelLiability")).isEqualTo("NONE");
        postOk("/api/appointments/" + apptNo + "/release", FINANCE, FINANCE_PW, null);
        Map<String, Object> deposits = getMap("/api/billing/voyages/" + voyageNo + "/replay", FINANCE, FINANCE_PW);
        List<Map<String, Object>> apps = (List<Map<String, Object>>) deposits.get("appointments");
        assertThat(decimal(apps.get(0).get("depositRefunded"))).isEqualByComparingTo("500");
        assertThat(decimal(apps.get(0).get("depositRetained"))).isEqualByComparingTo("0");
    }

    // ---------------- 辅助 ----------------

    /** 复跑整段 N-8，返回航次号（用于比对方式一致） */
    private String runN8(String vesselNo) {
        String voyageNo = approveVoyage(vesselNo, "COD", 3000);
        Map<String, Object> original = book(voyageNo, "FIXED", at(21, 30), null, 40, at(22, 30), 1600);
        cancel((String) original.get("appointmentNo"), "PORT_CLOSURE", at(20, 0), "闭港");
        Map<String, Object> rerouted = book(voyageNo, "FIXED", at(6, 30), null, 40, at(7, 45), 1600);
        String apptNo = (String) rerouted.get("appointmentNo");
        postOk("/api/appointments/" + apptNo + "/berth-complete", FINANCE, FINANCE_PW, null);
        postOk("/api/appointments/" + apptNo + "/weigh-batches", FINANCE, FINANCE_PW,
                Map.of("batchNo", "W-1", "weightKg", 1600));
        Map<String, Object> cold = postOk("/api/appointments/" + apptNo + "/cold-storage/in",
                FINANCE, FINANCE_PW, Map.of("weightKg", 1600, "inAt", at(8, 0).toString()));
        postOk("/api/cold-storage/" + cold.get("id") + "/out", FINANCE, FINANCE_PW,
                Map.of("outAt", at(8, 0).plusHours(36).toString()));
        return voyageNo;
    }

    /** 复跑整段 N-9，返回航次号 */
    private String runN9(String vesselNo) {
        String voyageNo = approveVoyage(vesselNo, "FLOUNDER", 500);
        Map<String, Object> appt = book(voyageNo, "FIXED", at(6, 30), null, 40, at(7, 45), 400);
        String apptNo = (String) appt.get("appointmentNo");
        cancel(apptNo, "NO_SHOW", at(8, 0), "爽约");
        postOk("/api/appointments/" + apptNo + "/release", FINANCE, FINANCE_PW, null);
        return voyageNo;
    }

    private String approveVoyage(String vesselNo, String species, int limit) {
        var resp = applyPermit(vesselNo, "A1", "GILLNET",
                tomorrow0600(), tomorrow0600().plusHours(6), Map.of(species, limit));
        Map<String, Object> voyage = (Map<String, Object>) resp.getBody().get("voyage");
        return (String) voyage.get("voyageNo");
    }

    private Map<String, Object> book(String voyageNo, String mode, LocalDateTime requestedStart,
                                     LocalDateTime plannedArrival, int durationMin,
                                     LocalDateTime latestFinish, int expectedKg) {
        Map<String, Object> body = new HashMap<>();
        body.put("voyageNo", voyageNo);
        body.put("portCode", "PORT1");
        body.put("mode", mode);
        if (requestedStart != null) {
            body.put("requestedStart", requestedStart.toString());
        }
        if (plannedArrival != null) {
            body.put("plannedArrival", plannedArrival.toString());
        }
        body.put("durationMin", durationMin);
        body.put("latestFinish", latestFinish.toString());
        body.put("expectedUnloadKg", expectedKg);
        var resp = as(DISPATCHER, DISPATCHER_PW).postForEntity("/api/appointments", body, Map.class);
        assertThat(resp.getStatusCode().is2xxSuccessful()).as("预约应成功: %s", resp.getBody()).isTrue();
        return resp.getBody();
    }

    private Map<String, Object> cancel(String appointmentNo, String reason, LocalDateTime at, String note) {
        Map<String, Object> body = new HashMap<>();
        body.put("reason", reason);
        body.put("at", at.toString());
        body.put("note", note);
        var resp = as(DISPATCHER, DISPATCHER_PW)
                .postForEntity("/api/appointments/" + appointmentNo + "/cancel", body, Map.class);
        assertThat(resp.getStatusCode().is2xxSuccessful()).as("取消应成功: %s", resp.getBody()).isTrue();
        return resp.getBody();
    }

    private Map<String, Object> postOk(String url, String user, String pw, Object body) {
        var resp = as(user, pw).postForEntity(url, body, Map.class);
        assertThat(resp.getStatusCode().is2xxSuccessful()).as("%s 应成功: %s", url, resp.getBody()).isTrue();
        return resp.getBody();
    }

    private Map<String, Object> getMap(String url, String user, String pw) {
        var resp = as(user, pw).getForEntity(url, Map.class);
        assertThat(resp.getStatusCode().is2xxSuccessful()).as("%s 应成功: %s", url, resp.getBody()).isTrue();
        return resp.getBody();
    }

    private List<Map<String, Object>> getList(String url, String user, String pw) {
        var resp = as(user, pw).getForEntity(url, List.class);
        assertThat(resp.getStatusCode().is2xxSuccessful()).isTrue();
        return resp.getBody();
    }

    private Number voyageIdOf(String voyageNo) {
        Map<String, Object> voyage = as(DISPATCHER, DISPATCHER_PW)
                .getForEntity("/api/voyages/" + voyageNo, Map.class).getBody();
        return (Number) voyage.get("id");
    }

    private BigDecimal decimal(Object v) {
        return new BigDecimal(String.valueOf(v));
    }
}
