package com.warehouse.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class SqlExecutorService {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    public List<Map<String, Object>> executeQuery(String sql) {
        try {
            if (sql == null || sql.trim().isEmpty()) {
                throw new IllegalArgumentException("SQL 语句不能为空");
            }

            String trimmedSql = sql.trim().toUpperCase();

            if (trimmedSql.startsWith("INSERT") ||
                    trimmedSql.startsWith("UPDATE") ||
                    trimmedSql.startsWith("DELETE") ||
                    trimmedSql.startsWith("DROP") ||
                    trimmedSql.startsWith("ALTER") ||
                    trimmedSql.startsWith("CREATE")) {
                throw new SecurityException("不允许执行修改或删除操作，只允许查询操作");
            }

            if (!trimmedSql.startsWith("SELECT") && !trimmedSql.startsWith("SHOW") && !trimmedSql.startsWith("DESC")) {
                throw new IllegalArgumentException("只支持 SELECT、SHOW、DESC 查询语句");
            }

            return jdbcTemplate.queryForList(sql);
        } catch (SecurityException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("执行 SQL 失败: " + e.getMessage(), e);
        }
    }
}
