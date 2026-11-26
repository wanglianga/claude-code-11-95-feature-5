package com.fishport.web;

import com.fishport.domain.*;
import com.fishport.service.BillingService;
import com.fishport.web.dto.Requests;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 港口服务计费与结算：费率版本、确认时段押金、靠泊/过磅批次/冷藏计费、取消责任、
 * 可追溯账单（只追加）、外部回执幂等、下一预约资格与结算回放。
 */
@Tag(name = "计费结算", description = "靠泊/过磅/冷藏/押金/爽约计费，取消责任与可追溯账单（只追加、回执幂等、资源未释放不退款）")
@RestController
@RequestMapping("/api")
public class BillingController {

    private final BillingService billingService;

    public BillingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @Operation(summary = "当前生效费率版本")
    @GetMapping("/rate-cards/active")
    public RateCard activeRate() {
        return billingService.activeRate();
    }

    @Operation(summary = "完成靠泊并计靠泊费", description = "每个已完成靠泊收一次；幂等，重复调用返回原账项")
    @PostMapping("/appointments/{appointmentNo}/berth-complete")
    public BillingService.EntryResult berthComplete(@PathVariable String appointmentNo, Authentication auth) {
        return billingService.markBerthCompleted(appointmentNo, auth.getName());
    }

    @Operation(summary = "登记实际过磅批次并计过磅费", description = "每个批次收一次；batchNo 幂等")
    @PostMapping("/appointments/{appointmentNo}/weigh-batches")
    public WeighBatch weighBatch(@PathVariable String appointmentNo,
                                 @Valid @RequestBody Requests.WeighBatchRequest req, Authentication auth) {
        return billingService.recordWeighBatch(appointmentNo, req.batchNo(), req.weightKg(),
                req.ticketNo(), req.weighedAt(), auth.getName());
    }

    @Operation(summary = "冷藏入库")
    @PostMapping("/appointments/{appointmentNo}/cold-storage/in")
    public ColdStorageSession coldIn(@PathVariable String appointmentNo,
                                     @Valid @RequestBody Requests.ColdInRequest req, Authentication auth) {
        return billingService.coldIn(appointmentNo, req.weightKg(), req.inAt(), auth.getName());
    }

    @Operation(summary = "冷藏出库并计冷藏费", description = "按开始后每个 24 小时段向上取整：吨数 × 段数 × 每吨每天费率")
    @PostMapping("/cold-storage/{sessionId}/out")
    public ColdStorageSession coldOut(@PathVariable Long sessionId,
                                      @RequestBody Requests.ColdOutRequest req, Authentication auth) {
        return billingService.coldOut(sessionId, req != null ? req.outAt() : null, auth.getName());
    }

    @Operation(summary = "确认资源已释放", description = "资源未确认释放前不得退款；释放后才结算押金")
    @PostMapping("/appointments/{appointmentNo}/release")
    public BillingService.DepositView release(@PathVariable String appointmentNo, Authentication auth) {
        return billingService.release(appointmentNo, auth.getName());
    }

    @Operation(summary = "出账/重发账单", description = "FINAL 航次最终总账；INCREMENTAL 分段出账并保留前后版本；两种方式最终应收退款一致")
    @PostMapping("/billing/voyages/{voyageNo}/bills")
    public BillingService.BillView issueBill(@PathVariable String voyageNo,
                                             @Valid @RequestBody Requests.IssueBillRequest req,
                                             Authentication auth) {
        return billingService.issueBill(voyageNo, Types.BillMode.valueOf(req.mode()), req.note(), auth.getName());
    }

    @Operation(summary = "航次账单（当前版本 + 历史版本 + 明细）")
    @GetMapping("/billing/voyages/{voyageNo}/bill")
    public BillingService.BillView getBill(@PathVariable String voyageNo) {
        return billingService.getBill(voyageNo);
    }

    @Operation(summary = "航次计费账项（只追加时间序）")
    @GetMapping("/billing/voyages/{voyageNo}/entries")
    public List<BillingEntry> entries(@PathVariable String voyageNo) {
        return billingService.entriesOf(voyageNo);
    }

    @Operation(summary = "航次各预约押金与取消责任")
    @GetMapping("/billing/voyages/{voyageNo}/deposits")
    public List<BillingService.DepositView> deposits(@PathVariable String voyageNo) {
        return billingService.depositsOf(voyageNo);
    }

    @Operation(summary = "差错更正", description = "只追加冲销账项，不修改原账项；幂等")
    @PostMapping("/billing/entries/{entryId}/correct")
    public BillingService.EntryResult correct(@PathVariable Long entryId,
                                              @Valid @RequestBody Requests.CorrectEntryRequest req,
                                              Authentication auth) {
        return billingService.correct(entryId, req.correctedAmount(), req.reason(), auth.getName());
    }

    @Operation(summary = "登记外部支付/退款回执", description = "receiptNo 唯一，重复回执不重复扣退")
    @PostMapping("/billing/receipts")
    public BillingReceipt recordReceipt(@Valid @RequestBody Requests.BillingReceiptRequest req) {
        return billingService.recordReceipt(req.receiptNo(), req.voyageNo(),
                Types.ReceiptKind.valueOf(req.kind()), req.amount(), req.note());
    }

    @Operation(summary = "下一预约资格", description = "仅船东责任的未结清取消阻断；港方闭港不误记为船东违约")
    @GetMapping("/billing/voyages/{voyageNo}/eligibility")
    public BillingService.Eligibility eligibility(@PathVariable String voyageNo) {
        return billingService.eligibility(voyageNo);
    }

    @Operation(summary = "计费结算回放", description = "重放账项/批次/冷藏/回执/账单，核对只追加、押金自洽、无重复记账、退款均以资源释放为前提")
    @GetMapping("/billing/voyages/{voyageNo}/replay")
    public BillingService.ReplayResult replay(@PathVariable String voyageNo) {
        return billingService.replay(voyageNo);
    }
}
