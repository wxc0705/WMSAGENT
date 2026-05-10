package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 销售趋势查询工具。
 * 用于查询商品近 7 天和近 30 天销量，支持指定商品或查看销售排行。
 */
@Component
public class SalesTrendQueryTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public SalesTrendQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "sales_trend_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 90;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Map<String, Object>> rows = repository.querySalesTrend(productIds, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到销售趋势数据。可能是近 30 天没有已审核或已完成的销售单。",
                    Map.of("rows", rows, "productIds", productIds),
                    "tool:sales_trend_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> AgentToolSupport.productLabel(row)
                + "：近7天销量 " + AgentToolSupport.intValue(row.get("sales7d"))
                + "，近30天销量 " + AgentToolSupport.intValue(row.get("sales30d"))
                + "，当前可用 " + AgentToolSupport.intValue(row.get("availableNum")), 8);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "销售趋势如下：\n" + detail,
                Map.of("rows", rows, "productIds", productIds),
                "tool:sales_trend_query",
                rows.size()
        ));
    }
}
