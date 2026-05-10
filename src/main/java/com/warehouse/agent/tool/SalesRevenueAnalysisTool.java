package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 销售营业额分析工具。
 * 用于回答“最近几天营业额”“本月销售额”“客户销售贡献”等需要实时统计销售金额的问题。
 */
@Component
public class SalesRevenueAnalysisTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public SalesRevenueAnalysisTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "sales_revenue_analysis";
    }

    @Override
    public String category() {
        return "analysis";
    }

    @Override
    public int order() {
        return 31;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        PeriodRange period = resolvePeriod(context);
        Map<String, Object> summary = repository.querySalesRevenueSummary(period.startTime(), period.endTime());
        List<Map<String, Object>> products = repository.querySalesRevenueProducts(period.startTime(), period.endTime(), LIMIT);
        List<Map<String, Object>> customers = repository.querySalesRevenueCustomers(period.startTime(), period.endTime(), LIMIT);

        int orderCount = AgentToolSupport.intValue(summary.get("orderCount"));
        int salesQuantity = AgentToolSupport.intValue(summary.get("salesQuantity"));
        if (orderCount <= 0) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    period.label() + "没有查到已审核或已完成的销售订单，暂时无法形成营业额分析。",
                    Map.of("summary", summary, "products", products, "customers", customers, "period", period.toData()),
                    "tool:sales_revenue_analysis",
                    0
            ));
        }

        String productDetail = AgentToolSupport.topRows(products, row -> AgentToolSupport.productLabel(row)
                + "：营业额 " + AgentToolSupport.formatMoney(row.get("salesAmount"))
                + "，销量 " + AgentToolSupport.intValue(row.get("salesQuantity"))
                + "，订单数 " + AgentToolSupport.intValue(row.get("orderCount")), 8);
        String customerDetail = AgentToolSupport.topRows(customers, row -> AgentToolSupport.text(row.get("customerName"))
                + "：贡献营业额 " + AgentToolSupport.formatMoney(row.get("salesAmount"))
                + "，订单数 " + AgentToolSupport.intValue(row.get("orderCount"))
                + "，客单价 " + AgentToolSupport.formatMoney(row.get("averageOrderAmount")), 5);

        String answer = period.label() + "营业额分析如下（口径：已审核或已完成销售单）：\n"
                + "总营业额：" + AgentToolSupport.formatMoney(summary.get("salesAmount"))
                + "，销售单数 " + orderCount
                + "，销售数量合计 " + salesQuantity
                + "，平均客单价 " + AgentToolSupport.formatMoney(summary.get("averageOrderAmount")) + "。\n"
                + "商品贡献排行：\n" + productDetail + "\n"
                + "客户贡献排行：\n" + customerDetail;

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                answer,
                Map.of("summary", summary, "products", products, "customers", customers, "period", period.toData()),
                "tool:sales_revenue_analysis",
                products.size()
        ));
    }

    private PeriodRange resolvePeriod(AgentToolContext context) {
        LocalDate today = LocalDate.now();
        Integer recentDays = context.intArg("recentDays");
        if (recentDays != null && recentDays > 0) {
            int safeDays = Math.min(recentDays, 365);
            return range("最近" + safeDays + "天", today.minusDays(safeDays - 1L), today.plusDays(1));
        }

        String dateRange = context.stringArg("dateRange").toLowerCase(Locale.ROOT);
        if ("today".equals(dateRange)) {
            return range("今天", today, today.plusDays(1));
        }
        if ("yesterday".equals(dateRange)) {
            return range("昨天", today.minusDays(1), today);
        }
        if ("last_7_days".equals(dateRange)) {
            return range("最近7天", today.minusDays(6), today.plusDays(1));
        }
        if ("last_30_days".equals(dateRange)) {
            return range("最近30天", today.minusDays(29), today.plusDays(1));
        }
        if ("this_month".equals(dateRange)) {
            LocalDate start = today.withDayOfMonth(1);
            return range("本月", start, start.plusMonths(1));
        }
        if ("last_month".equals(dateRange)) {
            LocalDate start = today.minusMonths(1).withDayOfMonth(1);
            return range("上月", start, start.plusMonths(1));
        }

        String question = context.normalizedQuestion();
        if (AgentToolSupport.containsAny(question, "今天", "今日")) {
            return range("今天", today, today.plusDays(1));
        }
        if (AgentToolSupport.containsAny(question, "昨天", "昨日")) {
            return range("昨天", today.minusDays(1), today);
        }
        if (AgentToolSupport.containsAny(question, "近几天", "最近几天")) {
            return range("最近7天", today.minusDays(6), today.plusDays(1));
        }
        Optional<Integer> days = recentDaysFromQuestion(question);
        if (days.isPresent()) {
            int safeDays = Math.min(days.get(), 365);
            return range("最近" + safeDays + "天", today.minusDays(safeDays - 1L), today.plusDays(1));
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

    private Optional<Integer> recentDaysFromQuestion(String question) {
        if (!AgentToolSupport.containsAny(question, "天", "日")
                || !AgentToolSupport.containsAny(question, "近", "最近")) {
            return Optional.empty();
        }
        return AgentToolSupport.firstNumber(question).stream()
                .filter(days -> days > 0)
                .boxed()
                .findFirst();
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
