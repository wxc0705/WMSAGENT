package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.service.OllamaService;
import com.warehouse.service.SqlAssistantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/ai")
public class AIController {

    @Autowired
    private OllamaService ollamaService;

    @Autowired
    private SqlAssistantService sqlAssistantService;

    // 虚拟人物王绯璃
    @GetMapping("/chat")
    public String chat(@RequestParam String msg) {
        return ollamaService.generate(msg);
    }

    // 获取SQL（不执行）
    @PostMapping("/sql/generate")
    public Result generateSql(@RequestBody Map<String, String> request) {
        try {
            String naturalLanguage = request.get("query");
            if (naturalLanguage == null || naturalLanguage.trim().isEmpty()) {
                return Result.error("查询描述不能为空");
            }

            String sql = sqlAssistantService.generateSql(naturalLanguage);

            Map<String, String> data = new HashMap<>();
            data.put("sql", sql);

            return Result.success(data);
        } catch (Exception e) {
            return Result.error("生成 SQL 失败: " + e.getMessage());
        }
    }

    // 作用是解释SQL
    @PostMapping("/sql/explain")
    public Result explainSql(@RequestBody Map<String, String> request) {
        try {
            String sql = request.get("sql");
            if (sql == null || sql.trim().isEmpty()) {
                return Result.error("SQL 语句不能为空");
            }

            String explanation = sqlAssistantService.explainSql(sql);

            Map<String, String> data = new HashMap<>();
            data.put("explanation", explanation);

            return Result.success(data);
        } catch (Exception e) {
            return Result.error("解释 SQL 失败: " + e.getMessage());
        }
    }

    // 作用是优化SQL
    @PostMapping("/sql/optimize")
    public Result optimizeSql(@RequestBody Map<String, String> request) {
        try {
            String sql = request.get("sql");
            if (sql == null || sql.trim().isEmpty()) {
                return Result.error("SQL 语句不能为空");
            }

            String optimization = sqlAssistantService.optimizeSql(sql);

            Map<String, String> data = new HashMap<>();
            data.put("optimization", optimization);

            return Result.success(data);
        } catch (Exception e) {
            return Result.error("优化 SQL 失败: " + e.getMessage());
        }
    }

    // 作用是转换SQL
    @PostMapping("/sql/to-mybatis")
    public Result convertToMybatis(@RequestBody Map<String, String> request) {
        try {
            String sql = request.get("sql");
            if (sql == null || sql.trim().isEmpty()) {
                return Result.error("SQL 语句不能为空");
            }

            String mybatisXml = sqlAssistantService.convertSqlToMybatis(sql);

            Map<String, String> data = new HashMap<>();
            data.put("mybatisXml", mybatisXml);

            return Result.success(data);
        } catch (Exception e) {
            return Result.error("转换 MyBatis 失败: " + e.getMessage());
        }
    }

    // SQL助手 - 生成并执行SQL，直接返回查询结果
    @PostMapping("/sql/assistant")
    public Result sqlAssistant(@RequestBody Map<String, String> request) {
        try {
            String query = request.get("query");
            if (query == null || query.trim().isEmpty()) {
                return Result.error("查询描述不能为空");
            }

            List<Map<String, Object>> results = sqlAssistantService.generateAndExecuteSql(query);

            Map<String, Object> data = new HashMap<>();
            data.put("results", results);
            data.put("count", results.size());

            return Result.success(data);
        } catch (Exception e) {
            return Result.error("SQL 助手处理失败: " + e.getMessage());
        }
    }


    // SQL助手 - 返回自然语言描述
    @PostMapping("/sql/assistant/natural")
    public Result sqlAssistantNatural(@RequestBody Map<String, String> request) {
        try {
            String query = request.get("query");
            if (query == null || query.trim().isEmpty()) {
                return Result.error("查询描述不能为空");
            }

            List<Map<String, Object>> results = sqlAssistantService.generateAndExecuteSql(query);

            String naturalLanguage = sqlAssistantService.convertResultToNaturalLanguage(query, results);

            Map<String, Object> data = new HashMap<>();
            data.put("description", naturalLanguage);
            data.put("count", results.size());

            return Result.success(data);
        } catch (Exception e) {
            return Result.error("SQL 助手处理失败: " + e.getMessage());
        }
    }

    // GET方式快速查询
    @GetMapping("/sql/assistant")
    public Result sqlAssistantGet(@RequestParam String query) {
        try {
            if (query == null || query.trim().isEmpty()) {
                return Result.error("查询描述不能为空");
            }

            List<Map<String, Object>> results = sqlAssistantService.generateAndExecuteSql(query);

            Map<String, Object> data = new HashMap<>();
            data.put("results", results);
            data.put("count", results.size());

            return Result.success(data);
        } catch (Exception e) {
            return Result.error("SQL 助手处理失败: " + e.getMessage());
        }
    }

    // GET方式快速查询 - 返回自然语言
    @GetMapping("/sql/assistant/natural")
    public Result sqlAssistantNaturalGet(@RequestParam String query) {
        try {
            if (query == null || query.trim().isEmpty()) {
                return Result.error("查询描述不能为空");
            }

            List<Map<String, Object>> results = sqlAssistantService.generateAndExecuteSql(query);

            String naturalLanguage = sqlAssistantService.convertResultToNaturalLanguage(query, results);

            Map<String, Object> data = new HashMap<>();
            data.put("description", naturalLanguage);
            data.put("count", results.size());

            return Result.success(data);
        } catch (Exception e) {
            return Result.error("SQL 助手处理失败: " + e.getMessage());
        }
    }
}
