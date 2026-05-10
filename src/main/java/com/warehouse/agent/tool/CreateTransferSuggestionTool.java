package com.warehouse.agent.tool;

import com.warehouse.notification.BusinessNotificationPublisher;
import com.warehouse.notification.NotificationMessage;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * 创建调拨建议通知工具。
 * 只生成待确认的调拨建议通知，不直接创建正式调拨单；正式单据仍由管理员确认后生成。
 */
@Component
public class CreateTransferSuggestionTool implements AgentTool {

    private static final int LIMIT = 8;

    private final AgentToolRepository repository;
    private final BusinessNotificationPublisher notificationPublisher;

    public CreateTransferSuggestionTool(AgentToolRepository repository,
                                        BusinessNotificationPublisher notificationPublisher) {
        this.repository = repository;
        this.notificationPublisher = notificationPublisher;
    }

    @Override
    public String name() {
        return "create_transfer_suggestion";
    }

    @Override
    public String category() {
        return "execution";
    }

    @Override
    public int order() {
        return 910;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Long> warehouseIds = repository.matchWarehouseIds(question, 3);

        if (productIds.isEmpty() || warehouseIds.isEmpty()) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    false,
                    "调拨建议参数不足",
                    "要生成调拨建议通知，需要明确商品和目标仓库。比如：确认给合肥一号仓扫码枪生成调拨建议。",
                    Map.of("productIds", productIds, "warehouseIds", warehouseIds, "confirmed", context.booleanArg("confirmed")),
                    "tool:create_transfer_suggestion",
                    0,
                    List.of("inventory_query", "transfer_record_query", "transfer_advice", name()),
                    List.of(),
                    List.of("缺少商品或目标仓库"),
                    List.of("补充商品名称/SKU", "补充目标仓库")
            ));
        }

        List<Map<String, Object>> rows = repository.queryTransferAdviceSources(productIds, warehouseIds, LIMIT);
        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    false,
                    "没有可调拨库存",
                    "没有找到其他仓库可调库存，暂不创建调拨建议通知。建议改走补货或采购建议。",
                    Map.of("productIds", productIds, "warehouseIds", warehouseIds, "rows", rows, "confirmed", context.booleanArg("confirmed")),
                    "tool:create_transfer_suggestion",
                    0,
                    List.of("inventory_query", "transfer_record_query", "transfer_advice", name()),
                    List.of("调拨口径：其他仓可用库存 > 0"),
                    List.of("没有来源仓可调库存"),
                    List.of("创建补货建议", "维护其他仓库存和库位")
            ));
        }

        OptionalInt requestedQty = context.intArg("quantity") == null
                ? AgentToolSupport.firstNumber(question)
                : OptionalInt.of(context.intArg("quantity"));
        String detail = AgentToolSupport.topRows(rows, row -> {
            int transferable = AgentToolSupport.intValue(row.get("transferableNum"));
            int suggested = requestedQty.isPresent() ? Math.min(requestedQty.getAsInt(), transferable) : transferable;
            return AgentToolSupport.productLabel(row)
                    + "：目标仓 " + AgentToolSupport.text(row.get("targetWarehouseName"))
                    + "，可从 " + AgentToolSupport.warehouseLabel(row, "fromWarehouseName", "fromLocationCode")
                    + " 调出，最多可调 " + transferable
                    + "，建议调拨 " + suggested;
        }, LIMIT);

        boolean confirmed = context.booleanArg("confirmed");
        if (!confirmed) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    false,
                    "已生成调拨建议草案，等待人工确认",
                    "我已整理出调拨建议草案，但还没有执行。确认后可以发送给管理员和仓库专员：\n" + detail,
                    Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds, "confirmed", false),
                    "tool:create_transfer_suggestion",
                    rows.size(),
                    List.of("inventory_query", "transfer_record_query", "transfer_advice", name()),
                    List.of("目标仓可用库存、来源仓可调库存、来源库位"),
                    List.of("执行型工具需要人工确认，当前没有 confirmed=true"),
                    List.of("用户确认后再次调用 create_transfer_suggestion，参数 confirmed=true")
            ));
        }

        NotificationMessage message = new NotificationMessage();
        message.setType("TRANSFER_REQUESTED");
        message.setTitle("AI调拨建议");
        message.setContent("AI 生成以下调拨建议，待管理员确认：\n" + detail);
        message.setLevel("warning");
        message.setBusinessType("AI_TRANSFER_SUGGESTION");
        message.setRoute("/inventoryTransfer");
        message.setRoles(List.of("Administrator", "Warehouse Staff"));
        notificationPublisher.publishAfterCommit(message);

        return Optional.of(AgentToolResult.structured(
                name(),
                category(),
                true,
                "已发送调拨建议通知",
                "已把调拨建议发送给管理员和仓库专员，正式调拨单仍需管理员确认后生成：\n" + detail,
                Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds, "confirmed", true, "targetRoles", message.getRoles()),
                "tool:create_transfer_suggestion",
                rows.size(),
                List.of("inventory_query", "transfer_record_query", "transfer_advice", name()),
                List.of("RabbitMQ 通知", "biz_notification 落库消费链路"),
                List.of(),
                List.of("管理员确认调拨方案", "仓库专员执行正式调拨单")
        ));
    }
}
