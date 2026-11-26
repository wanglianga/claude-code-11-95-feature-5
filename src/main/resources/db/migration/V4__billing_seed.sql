-- 计费费率初始版本：靠泊 600 / 过磅批次 200 / 冷藏 30 元每吨每天 / 押金 500 / 爽约 300 / 提前 2 小时取消免罚
INSERT INTO rate_cards (version, berth_fee, weigh_fee, cold_per_ton_day, deposit_per_slot,
                        no_show_fee, cancel_cutoff_hours, cold_rounding, active)
VALUES ('RC-2026-V1', 600.00, 200.00, 30.00, 500.00, 300.00, 2, 'CEIL_24H', TRUE);
