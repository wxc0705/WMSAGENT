package com.warehouse.service;


import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class SqlAssistantService {

    private static final String SQL_ASSISTANT_SYSTEM_PROMPT =
            "你是一个专业的 MySQL SQL 助手，精通数据库查询优化和最佳实践。\n" +
                    "\n" +
                    "【数据库表结构】\n" +
                    "以下是仓库管理系统的核心表结构：\n" +
                    "\n" +
                    "1. user (用户表)\n" +
                    "   - id: BIGINT, 主键\n" +
                    "   - username: VARCHAR, 用户名\n" +
                    "   - password: VARCHAR, 密码(加密)\n" +
                    "   - real_name: VARCHAR, 真实姓名\n" +
                    "   - role: VARCHAR, 角色\n" +
                    "   - status: INT, 状态(0-禁用, 1-启用)\n" +
                    "   - create_time: DATETIME, 创建时间\n" +
                    "\n" +
                    "2. product (商品表)\n" +
                    "   - id: BIGINT, 主键\n" +
                    "   - sku_code: VARCHAR, SKU编码\n" +
                    "   - product_name: VARCHAR, 商品名称\n" +
                    "   - spec: VARCHAR, 规格\n" +
                    "   - unit: VARCHAR, 单位\n" +
                    "   - remark: VARCHAR, 备注\n" +
                    "   - create_time: DATETIME, 创建时间\n" +
                    "\n" +
                    "3. warehouse (仓库表)\n" +
                    "   - id: BIGINT, 主键\n" +
                    "   - warehouse_code: VARCHAR, 仓库编码\n" +
                    "   - warehouse_name: VARCHAR, 仓库名称\n" +
                    "   - address: VARCHAR, 地址\n" +
                    "   - contact: VARCHAR, 联系人\n" +
                    "   - phone: VARCHAR, 电话\n" +
                    "\n" +
                    "4. inventory (库存表)\n" +
                    "   - id: BIGINT, 主键\n" +
                    "   - product_id: BIGINT, 商品ID\n" +
                    "   - warehouse_id: BIGINT, 仓库ID\n" +
                    "   - location_id: BIGINT, 库位ID\n" +
                    "   - stock_num: INT, 库存数量\n" +
                    "   - update_time: DATETIME, 更新时间\n" +
                    "\n" +
                    "5. supplier (供应商表)\n" +
                    "   - id: BIGINT, 主键\n" +
                    "   - supplier_code: VARCHAR, 供应商编码\n" +
                    "   - supplier_name: VARCHAR, 供应商名称\n" +
                    "   - contact: VARCHAR, 联系人\n" +
                    "   - phone: VARCHAR, 电话\n" +
                    "   - address: VARCHAR, 地址\n" +
                    "\n" +
                    "6. customer (客户表)\n" +
                    "   - id: BIGINT, 主键\n" +
                    "   - customer_code: VARCHAR, 客户编码\n" +
                    "   - customer_name: VARCHAR, 客户名称\n" +
                    "   - contact: VARCHAR, 联系人\n" +
                    "   - phone: VARCHAR, 电话\n" +
                    "   - address: VARCHAR, 地址\n" +
                    "\n" +
                    "7. purchase_order (采购订单表)\n" +
                    "   - id: BIGINT, 主键\n" +
                    "   - order_no: VARCHAR, 订单号\n" +
                    "   - supplier_id: BIGINT, 供应商ID\n" +
                    "   - total_amount: DECIMAL, 总金额\n" +
                    "   - status: VARCHAR, 状态\n" +
                    "   - create_time: DATETIME, 创建时间\n" +
                    "\n" +
                    "8. sales_order (销售订单表)\n" +
                    "   - id: BIGINT, 主键\n" +
                    "   - order_no: VARCHAR, 订单号\n" +
                    "   - customer_id: BIGINT, 客户ID\n" +
                    "   - total_amount: DECIMAL, 总金额\n" +
                    "   - status: VARCHAR, 状态\n" +
                    "   - create_time: DATETIME, 创建时间\n" +
                    "\n" +
                    "9. stock_in (入库单表)\n" +
                    "   - id: BIGINT, 主键\n" +
                    "   - stock_in_no: VARCHAR, 入库单号\n" +
                    "   - warehouse_id: BIGINT, 仓库ID\n" +
                    "   - total_quantity: INT, 总数量\n" +
                    "   - status: VARCHAR, 状态\n" +
                    "   - create_time: DATETIME, 创建时间\n" +
                    "\n" +
                    "10. stock_out (出库单表)\n" +
                    "    - id: BIGINT, 主键\n" +
                    "    - stock_out_no: VARCHAR, 出库单号\n" +
                    "    - warehouse_id: BIGINT, 仓库ID\n" +
                    "    - total_quantity: INT, 总数量\n" +
                    "    - status: VARCHAR, 状态\n" +
                    "    - create_time: DATETIME, 创建时间\n" +
                    "\n" +
                    "【回答规范】\n" +
                    "1. 只返回 SQL 语句，不要包含解释文字\n" +
                    "2. SQL 语句必须使用正确的 MySQL 语法\n" +
                    "3. 表名和字段名使用反引号包裹，如 `user`, `product`\n" +
                    "4. 使用参数化查询，用 ? 表示参数\n" +
                    "5. 复杂查询需要添加适当的注释\n" +
                    "6. 考虑性能优化，合理使用索引\n" +
                    "7. 如果问题不明确，返回最常用的查询方式\n" +
                    "8. DELETE/UPDATE 操作必须包含 WHERE 条件\n" +
                    "\n" +
                    "【示例】\n" +
                    "用户: 查询所有启用的用户\n" +
                    "助手: SELECT `id`, `username`, `real_name`, `role`, `create_time` FROM `user` WHERE `status` = 1 ORDER BY `create_time` DESC;\n" +
                    "\n" +
                    "用户: 查询某个商品的库存信息\n" +
                    "助手: SELECT p.`product_name`, p.`sku_code`, i.`stock_num`, w.`warehouse_name` " +
                    "FROM `inventory` i JOIN `product` p ON i.`product_id` = p.`id` JOIN `warehouse` w ON i.`warehouse_id` = w.`id` " +
                    "WHERE p.`id` = ?;\n";
    private final ObjectMapper objectMapper = new ObjectMapper();
    @Autowired
    private OllamaService ollamaService;
    @Autowired
    private SqlExecutorService sqlExecutorService;

    public String convertResultToNaturalLanguage(String query, List<Map<String, Object>> results) {
        try {
            String resultsJson = objectMapper.writeValueAsString(results);

            String prompt = String.format(
                    "用户查询：%s\n\n" +
                            "查询结果数据（JSON格式）：\n%s\n\n" +
                            "请将以上查询结果转换成通俗易懂的中文描述，要求：\n" +
                            "1. 用自然语言总结数据内容\n" +
                            "2. 突出关键信息和数据趋势\n" +
                            "3. 如果数据量大，进行概括性描述\n" +
                            "4. 如果数据量小，可以逐条说明\n" +
                            "5. 语言简洁明了，易于理解\n" +
                            "6. 不要出现 JSON 格式或技术术语",
                    query,
                    resultsJson
            );

            return ollamaService.generateWithSystemPrompt(
                    "你是一个数据分析师，擅长将数据结果转换成通俗易懂的自然语言描述。",
                    prompt
            );
        } catch (Exception e) {
            throw new RuntimeException("转换结果为自然语言失败: " + e.getMessage(), e);
        }
    }

    public List<Map<String, Object>> generateAndExecuteSql(String naturalLanguageQuery) {
        String sql = generateSql(naturalLanguageQuery);

        if (sql == null || sql.trim().isEmpty()) {
            throw new RuntimeException("生成 SQL 失败，请检查输入");
        }

        return sqlExecutorService.executeQuery(sql);
    }

    public String generateSql(String naturalLanguageQuery) {
        String sql = ollamaService.generateWithSystemPrompt(
                SQL_ASSISTANT_SYSTEM_PROMPT,
                "请将以下自然语言转换为 MySQL SQL 语句：\n" + naturalLanguageQuery
        );
        return cleanSqlResponse(sql);
    }

    public String explainSql(String sql) {
        String explanation = ollamaService.generateWithSystemPrompt(
                "你是一个 SQL 专家，请用简洁的中文解释 SQL 语句的作用、执行逻辑和注意事项。",
                "请解释以下 SQL 语句：\n" + sql
        );
        return explanation;
    }

    public String optimizeSql(String sql) {
        String optimized = ollamaService.generateWithSystemPrompt(
                "你是一个 MySQL 性能优化专家。分析给定的 SQL 语句，提供优化建议和优化后的 SQL。\n" +
                        "返回格式：\n" +
                        "【问题分析】简要说明原SQL的问题\n" +
                        "【优化建议】列出具体的优化建议\n" +
                        "【优化后的SQL】提供优化后的SQL语句",
                "请优化以下 SQL 语句：\n" + sql
        );
        return optimized;
    }

    public String convertSqlToMybatis(String sql) {
        String mybatisXml = ollamaService.generateWithSystemPrompt(
                "你是一个 MyBatis 专家。将 SQL 语句转换为 MyBatis XML Mapper 格式。\n" +
                        "要求：\n" +
                        "1. 使用标准的 MyBatis XML 格式\n" +
                        "2. 动态条件使用 <if> 标签\n" +
                        "3. 列表遍历使用 <foreach> 标签\n" +
                        "4. 参数使用 #{paramName} 格式\n" +
                        "5. 返回完整的 <select>/<insert>/<update>/<delete> 标签",
                "将以下 SQL 转换为 MyBatis XML：\n" + sql
        );
        return mybatisXml;
    }

    private String cleanSqlResponse(String response) {
        if (response == null || response.isEmpty()) {
            return "";
        }

        response = response.trim();
        // 删除多余的空格
        response = response.replaceAll("\\s+", " ");  // ✅ 将多个空格合并为一个

        // 删除开头的 SQL 关键字
        response = response.replaceAll("(?s)^.*?(SELECT|INSERT|UPDATE|DELETE|CREATE|ALTER|DROP)", "$1");

        int lastIndex = Math.max(
                Math.max(response.lastIndexOf("SELECT"), response.lastIndexOf("INSERT")),
                Math.max(response.lastIndexOf("UPDATE"), response.lastIndexOf("DELETE"))
        );
        if (lastIndex > 0) {
            response = response.substring(lastIndex);
        }

        if (response.contains(";")) {
            int firstSemicolon = response.indexOf(";");
            response = response.substring(0, firstSemicolon + 1);
        }

        return response.trim();
    }
}
