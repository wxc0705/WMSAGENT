package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 客户查询工具。
 * 用于查询客户列表、客户等级、联系人、销售金额和订单数。
 */
@Component
public class CustomerQueryTool implements AgentTool {

    private static final int LIMIT = 30;

    private final AgentToolRepository repository;

    public CustomerQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "customer_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 40;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> customerIds = repository.matchCustomerIds(question, 8);
        List<Map<String, Object>> rows = repository.queryCustomers(customerIds, question, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到客户信息。可以补充客户名称、客户编码、联系人或手机号再查一次。",
                    Map.of("rows", rows, "customerIds", customerIds),
                    "tool:customer_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> AgentToolSupport.text(row.get("customerName"))
                + " / " + AgentToolSupport.text(row.get("customerCode"))
                + "，等级 " + AgentToolSupport.text(row.get("customerLevel"))
                + "，联系人 " + AgentToolSupport.text(row.get("contactPerson"))
                + "，电话 " + AgentToolSupport.text(row.get("contactPhone"))
                + "，订单数 " + AgentToolSupport.intValue(row.get("orderCount"))
                + "，销售金额 " + AgentToolSupport.formatMoney(row.get("totalSalesAmount")), 10);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "查到 " + rows.size() + " 条客户信息，主要客户如下：\n" + detail,
                Map.of("rows", rows, "customerIds", customerIds),
                "tool:customer_query",
                rows.size()
        ));
    }
}
