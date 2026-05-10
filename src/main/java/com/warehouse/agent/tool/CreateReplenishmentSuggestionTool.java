package com.warehouse.agent.tool;

import com.warehouse.notification.BusinessNotificationPublisher;
import com.warehouse.notification.NotificationMessage;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 创建补货建议通知工具。
 * 这是执行型工具，只在用户明确确认后才发送通知；未确认时只返回草案，避免 AI 直接推进业务流程。
 */
@Component
public class CreateReplenishmentSuggestionTool implements AgentTool {

    private static final int LIMIT = 8;

    private final AgentToolRepository repository;
    private final BusinessNotificationPublisher notificationPublisher;

    public CreateReplenishmentSuggestionTool(AgentToolRepository repository,
                                             BusinessNotificationPublisher notificationPublisher) {
        this.repository = repository;
        this.notificationPublisher = notificationPublisher;
    }

    @Override
    public String name() {
        return "create_replenishment_suggestion";
    }

    @Override
    public String category() {
        return "execution";
    }

    @Override
    public int order() {
        return 900;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Map<String, Object>> rows = repository.queryReplenishmentAdvice(productIds, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    false,
                    "没有可生成补货建议的商品",
                    "目前没有查到触发补货建议的商品，暂不创建补货建议通知。",
                    Map.of("rows", rows, "productIds", productIds, "confirmed", context.booleanArg("confirmed")),
                    "tool:create_replenishment_suggestion",
                    0,
                    List.of("inventory_anomaly_analysis", "sales_trend_query", "replenishment_advice", name()),
                    List.of("补货口径：可用库存 <= 安全库存，并结合近30天销量估算建议量"),
                    List.of("没有符合条件的数据"),
                    List.of("维护安全库存", "确认库存数据是否完整")
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> {
            int safe = AgentToolSupport.intValue(row.get("safeStock"));
            int available = AgentToolSupport.intValue(row.get("availableNum"));
            int sales30d = AgentToolSupport.intValue(row.get("sales30d"));
            int suggested = suggestedPurchaseQty(safe, available, sales30d);
            return AgentToolSupport.productLabel(row)
                    + "：可用 " + available
                    + "，安全库存 " + safe
                    + "，近30天销量 " + sales30d
                    + "，建议补货 " + suggested;
        }, LIMIT);

        boolean confirmed = context.booleanArg("confirmed");
        if (!confirmed) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    false,
                    "已生成补货建议草案，等待人工确认",
                    "我已整理出补货建议草案，但还没有执行。确认后可以发送给采购专员和管理员：\n" + detail,
                    Map.of("rows", rows, "productIds", productIds, "confirmed", false),
                    "tool:create_replenishment_suggestion",
                    rows.size(),
                    List.of("inventory_anomaly_analysis", "sales_trend_query", "replenishment_advice", name()),
                    List.of("可用库存、安全库存、近30天销量"),
                    List.of("执行型工具需要人工确认，当前没有 confirmed=true"),
                    List.of("用户确认后再次调用 create_replenishment_suggestion，参数 confirmed=true")
            ));
        }

        NotificationMessage message = new NotificationMessage();
        message.setType("LOW_STOCK");
        message.setTitle("AI补货建议");
        message.setContent("AI 发现以下商品建议补货：\n" + detail);
        message.setLevel("warning");
        message.setBusinessType("AI_REPLENISHMENT_SUGGESTION");
        message.setRoute("/purchase");
        message.setRoles(List.of("Purchasing Staff", "Administrator"));
        notificationPublisher.publishAfterCommit(message);

        return Optional.of(AgentToolResult.structured(
                name(),
                category(),
                true,
                "已发送补货建议通知",
                "已把补货建议发送给采购专员和管理员，建议他们确认后转采购单：\n" + detail,
                Map.of("rows", rows, "productIds", productIds, "confirmed", true, "targetRoles", message.getRoles()),
                "tool:create_replenishment_suggestion",
                rows.size(),
                List.of("inventory_anomaly_analysis", "sales_trend_query", "replenishment_advice", name()),
                List.of("RabbitMQ 通知", "biz_notification 落库消费链路"),
                List.of(),
                List.of("采购专员确认供应商和采购数量", "管理员审核后生成正式采购单")
        ));
    }

    private int suggestedPurchaseQty(int safeStock, int available, int sales30d) {
        int dailyAverage = (int) Math.ceil(sales30d / 30.0);
        int targetStock = Math.max(safeStock * 2, dailyAverage * 14);
        if (targetStock <= 0) {
            targetStock = Math.max(safeStock, 1);
        }
        return Math.max(targetStock - available, 1);
    }
}
