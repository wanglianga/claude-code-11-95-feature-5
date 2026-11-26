package com.fishport.domain;

/** 领域枚举汇总 */
public final class Types {

    private Types() {
    }

    /** 许可申请状态 */
    public enum ApplicationStatus { PENDING, APPROVED, REJECTED }

    /** 许可证状态 */
    public enum PermitStatus { ACTIVE, CLOSED }

    /** 航次状态机：获批 -> 离港 -> 返港 -> 卸货 -> (复称) -> 结案 */
    public enum VoyageState { APPROVED, DEPARTED, RETURNED, UNLOADING, REWEIGHING, CLOSED }

    /** 卸货记录状态 */
    public enum UnloadStatus { DECLARED, WEIGHED, DISPUTED, REWEIGHED, SIGNED }

    /** 额度账流水类型：保留 / 扣减 / 释放 / 调整 */
    public enum LedgerType { RESERVE, DEDUCT, RELEASE, ADJUST }

    /** 预约模式：固定时段 / 滚动叫号 */
    public enum ApptMode { FIXED, ROLLING }

    /** 预约状态 */
    public enum ApptStatus { BOOKED, SCHEDULED, CHECKED_IN, RESCHEDULED, DONE, CANCELLED }

    /** 争议类型：重量争议 / 混装来源不清 / 许可证过期 */
    public enum DisputeType { WEIGHT_DISPUTE, MIXED_LOAD, PERMIT_EXPIRED }

    public enum DisputeStatus { OPEN, RESOLVED }

    /** 通知类型：排定 / 改期 / 队列变化 / 叫号 / 取消 / 结算 */
    public enum NotificationType { SCHEDULED, RESCHEDULED, QUEUE_CHANGED, CALLED, CANCELLED, BILL_ISSUED }

    /** 押金状态：无 / 已收 / 部分结清（尚需退款或抵扣）/ 已结清 */
    public enum DepositStatus { NONE, HELD, PARTIAL, SETTLED }

    /** 取消责任方：无 / 船东 / 港方（闭港或港方取消） */
    public enum CancelLiability { NONE, OWNER, PORT }

    /** 取消原因：船东取消 / 港方闭港 / 未到港爽约 */
    public enum CancelReason { OWNER_CANCEL, PORT_CLOSURE, NO_SHOW }

    /** 计费账项类型：靠泊 / 过磅批次 / 冷藏 / 爽约费 / 押金收取 / 押金退款 / 差错更正冲销 */
    public enum BillingEntryType {
        BERTH, WEIGH_BATCH, COLD_STORAGE, NO_SHOW_FEE, DEPOSIT_HELD, DEPOSIT_REFUND, REVERSAL
    }

    /** 结算方式：航次全部服务结束后一张总账 / 服务分段先出已确定明细再追加 */
    public enum BillMode { FINAL, INCREMENTAL }

    public enum BillStatus { PROVISIONAL, FINAL }

    /** 财务回执：收款 / 退款 */
    public enum ReceiptKind { PAY, REFUND }

    public enum ReceiptStatus { REPORTED, ACKED }

    /** 航次事件类型（用于历史回放） */
    public enum VoyageEventType {
        PERMIT_ISSUED, DEPART, ARRIVE, UNLOAD_DECLARED, WEIGH_TICKET, REWEIGH_TICKET,
        SIGN, DISPUTE_RAISED, DISPUTE_RESOLVED, NOTE_ADDED, CLOSE
    }

    /** 监管回执事件类型 */
    public enum ReceiptEventType { PERMIT_ISSUED, VOYAGE_DEPARTED, VOYAGE_RETURNED, VOYAGE_CLOSED }
}
