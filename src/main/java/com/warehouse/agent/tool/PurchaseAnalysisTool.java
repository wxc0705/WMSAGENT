package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 采购分析工具。
 * 用于回答“本月采购金额”“采购了哪些商品”等需要实时统计采购数据的问题。
 */
@Component
public class PurchaseAnalysisTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public PurchaseAnalysisTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "purchase_analysis";
    }

    @Override
    public String category() {
        return "analysis";
    }

    @Override
    public int order() {
        return 30;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        PeriodRange period = resolvePeriod(context.normalizedQuestion());
        Map<String, Object> summary = repository.queryPurchaseAnalysisSummary(period.startTime(), period.endTime());
        List<Map<String, Object>> products = repository.queryPurchaseAnalysisProducts(period.startTime(), period.endTime(), LIMIT);

        int orderCount = AgentToolSupport.intValue(summary.get("orderCount"));
        int purchaseQuantity = AgentToolSupport.intValue(summary.get("purchaseQuantity"));
        if (orderCount <= 0 || products.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    period.label() + "没有查到已审核或已完成的采购记录。",
                    Map.of("summary", summary, "products", products, "period", period.toData()),
                    "tool:purchase_analysis",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(products, row -> AgentToolSupport.productLabel(row)
                + "：采购数量 " + AgentToolSupport.intValue(row.get("purchaseQuantity"))
                + "，已入库 " + AgentToolSupport.intValue(row.get("receivedQuantity"))
                + "，采购金额 " + AgentToolSupport.formatMoney(row.get("purchaseAmount"))
                + "，涉及采购单 " + AgentToolSupport.intValue(row.get("orderCount")) + " 张", 8);

        String answer = period.label() + "采购分析如下（口径：已审核或已完成采购单）：\n"
                + "采购总金额：" + AgentToolSupport.formatMoney(summary.get("purchaseAmount"))
                + "，采购单数 " + orderCount
                + "，采购数量合计 " + purchaseQuantity + "。\n"
                + "采购商品排行：\n" + detail;

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                answer,
                Map.of("summary", summary, "products", products, "period", period.toData()),
                "tool:purchase_analysis",
                products.size()
        ));
    }

    /**
     * 解析用户问题里的时间范围。
     * 没有明确时间时默认查本月，符合“采购金额分析”的常见业务口径。
     */
    private PeriodRange resolvePeriod(String question) {
        LocalDate today = LocalDate.now();
        if (AgentToolSupport.containsAny(question, "今天", "今日")) {
            return range("今天", today, today.plusDays(1));
        }
        if (AgentToolSupport.containsAny(question, "昨天", "昨日")) {
            return range("昨天", today.minusDays(1), today);
        }
        if (AgentToolSupport.containsAny(question, "近7天", "最近7天", "最近一周", "一个星期")) {
            return range("最近7天", today.minusDays(6), today.plusDays(1));
        }
        if (AgentToolSupport.containsAny(question, "近30天", "最近30天")) {
            return range("最近30天", today.minusDays(29), today.plusDays(1));
        }
        if (AgentToolSupport.containsAny(question, "本周", "这周")) {
            LocalDate start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            return range("本周", start, start.plusDays(7));
        }
        if (AgentToolSupport.containsAny(question, "上月", "上个月")) {
            LocalDate start = today.minusMonths(1).withDayOfMonth(1);
            return range("上月", start, start.plusMonths(1));
        }
        LocalDate start = today.withDayOfMonth(1);
        return range("本月", start, start.plusMonths(1));
    }

    private PeriodRange range(String label, LocalDate startDate, LocalDate endDate) {
        return new PeriodRange(label, startDate.atStartOfDay(), endDate.atStartOfDay());
    }

    private record PeriodRange(String label, LocalDateTime startTime, LocalDateTime endTime) {
        Map<String, Object> toData() {
            return Map.of(
                    "label", label,
                    "startTime", startTime,
                    "endTime", endTime
            );
        }
    }
}
