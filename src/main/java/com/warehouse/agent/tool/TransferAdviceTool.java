package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * 库存调拨建议工具。
 * 当目标仓库库存不足时，查询其他仓库可用库存并给出调出仓库、库位和建议数量。
 */
@Component
public class TransferAdviceTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public TransferAdviceTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "transfer_advice";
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
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Long> warehouseIds = repository.matchWarehouseIds(question, 3);

        if (productIds.isEmpty()) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    true,
                    "需要先明确商品再生成调拨建议",
                    "要给出调拨方案，我还需要知道具体商品。比如：合肥一号仓扫码枪不够出库怎么办？",
                    Map.of("productIds", productIds, "warehouseIds", warehouseIds, "suggestionCount", 0),
                    "tool:transfer_advice",
                    0,
                    List.of(name()),
                    List.of("调拨建议需要先识别具体商品"),
                    List.of("可以直接点名商品名或 SKU"),
                    List.of("补充商品后再查调拨来源", "若是出库不足，也可以先看销售出库风险")
            ));
        }
        if (warehouseIds.isEmpty()) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    true,
                    "需要先明确目标仓库再生成调拨建议",
                    "要给出调拨方案，我还需要知道目标仓库。比如：合肥一号仓扫码枪不够出库怎么办？",
                    Map.of("productIds", productIds, "warehouseIds", warehouseIds, "suggestionCount", 0),
                    "tool:transfer_advice",
                    0,
                    List.of(name()),
                    List.of("调拨建议需要先识别具体目标仓库"),
                    List.of("可以直接点名目标仓库"),
                    List.of("补充仓库后再查可调拨来源", "若是出库不足，也可以先看销售出库风险")
            ));
        }

        List<Map<String, Object>> rows = repository.queryTransferAdviceSources(productIds, warehouseIds, LIMIT);
        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    true,
                    "没有找到可调拨库存来源",
                    "没有找到其他仓库可调拨库存。建议先走补货建议，或者检查商品库存和可用库位是否已经被锁定。",
                    Map.of("productIds", productIds, "warehouseIds", warehouseIds, "rows", rows, "sourceCount", 0),
                    "tool:transfer_advice",
                    0,
                    List.of(name()),
                    List.of("调拨建议来源于其他仓库的可用库存"),
                    List.of("可以先检查商品是否有库存但被锁定"),
                    List.of("先走补货建议", "核对商品库存和可用库位")
            ));
        }

        OptionalInt requestedQty = AgentToolSupport.firstNumber(question);
        String detail = AgentToolSupport.topRows(rows, row -> {
            int transferable = AgentToolSupport.intValue(row.get("transferableNum"));
            int targetAvailable = AgentToolSupport.intValue(row.get("targetAvailableNum"));
            int suggested = requestedQty.isPresent()
                    ? Math.min(requestedQty.getAsInt(), transferable)
                    : transferable;
            return AgentToolSupport.productLabel(row)
                    + "：目标仓 " + AgentToolSupport.text(row.get("targetWarehouseName"))
                    + " 当前可用 " + targetAvailable
                    + "，可从 " + AgentToolSupport.warehouseLabel(row, "fromWarehouseName", "fromLocationCode")
                    + " 调出，最多可调 " + transferable
                    + "，本次建议 " + suggested;
        }, 6);

        String answer = "可以走库存调拨。推荐方案如下：\n" + detail
                + "\n后续流程：先生成调拨建议单，由管理员确认方案，再由仓库专员执行调拨，完成后继续销售出库。";
        return Optional.of(AgentToolResult.structured(
                name(),
                category(),
                true,
                "找到 " + rows.size() + " 条可调拨来源，优先从可调拨量高的仓库发起调拨",
                answer,
                Map.of("productIds", productIds, "warehouseIds", warehouseIds, "rows", rows, "sourceCount", rows.size()),
                "tool:transfer_advice",
                rows.size(),
                List.of(name()),
                List.of("优先使用可调拨数量高的仓位"),
                List.of("目标仓若已存在库存不足，应先确认调拨单"),
                List.of("生成调拨建议单", "管理员确认后由仓库执行")
        ));
    }
}
