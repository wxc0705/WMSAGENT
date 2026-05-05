package com.warehouse.service;

import com.warehouse.common.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * SQL 只读执行服务。
 * 该服务只负责执行已经生成好的查询 SQL，并在执行前拦截写入、删除、建表和残缺查询语句。
 */
@Service
public class SqlExecutorService {

    private static final Logger log = LoggerFactory.getLogger(SqlExecutorService.class);

    private final JdbcTemplate jdbcTemplate;

    public SqlExecutorService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 执行只读查询。
     * 允许 SELECT、SHOW、DESC；禁止修改类 SQL；DESC/SHOW/SELECT 必须是完整语句，避免模型生成 DESC; 这类残缺 SQL 后直接打到数据库。
     */
    public List<Map<String, Object>> executeQuery(String sql) {
        try {
            if (sql == null || sql.trim().isEmpty()) {
                throw new IllegalArgumentException("SQL 语句不能为空");
            }

            validateReadOnlySql(sql);

            return jdbcTemplate.queryForList(sql);
        } catch (SecurityException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Execute readonly SQL failed, sql={}", sql, e);
            throw new BusinessException("执行 SQL 失败");
        }
    }

    /**
     * 校验 SQL 是否为完整的只读查询。
     * 这里做最后一道保护，即使上游模型或 SQL 清洗逻辑出错，也不会执行危险 SQL 或残缺 SQL。
     */
    private void validateReadOnlySql(String sql) {
        String normalizedSql = sql.trim().replaceAll("\\s+", " ");
        String upperSql = normalizedSql.toUpperCase();

        if (containsMultipleStatements(normalizedSql)) {
            throw new SecurityException("不允许一次执行多条 SQL");
        }

        if (upperSql.startsWith("INSERT")
                || upperSql.startsWith("UPDATE")
                || upperSql.startsWith("DELETE")
                || upperSql.startsWith("DROP")
                || upperSql.startsWith("ALTER")
                || upperSql.startsWith("CREATE")
                || upperSql.startsWith("TRUNCATE")
                || upperSql.startsWith("GRANT")
                || upperSql.startsWith("REVOKE")) {
            throw new SecurityException("不允许执行修改或删除操作，只允许查询操作");
        }

        if (upperSql.startsWith("DESC")) {
            if (!normalizedSql.matches("(?is)^DESC\\s+[`a-zA-Z0-9_\\.]+\\s*;?$")) {
                throw new IllegalArgumentException("DESC 查询必须指定表名");
            }
            return;
        }

        if (upperSql.startsWith("SHOW")) {
            if (!normalizedSql.matches("(?is)^SHOW\\s+.+;?$")) {
                throw new IllegalArgumentException("SHOW 查询必须指定完整内容");
            }
            return;
        }

        if (upperSql.startsWith("SELECT")) {
            if (normalizedSql.matches("(?is)^SELECT\\s*;?$")) {
                throw new IllegalArgumentException("SELECT 查询必须指定字段和数据来源");
            }
            return;
        }

        throw new IllegalArgumentException("只支持 SELECT、SHOW、DESC 查询语句");
    }

    private boolean containsMultipleStatements(String sql) {
        String withoutTrailingSemicolon = sql.replaceFirst(";\\s*$", "");
        return withoutTrailingSemicolon.contains(";");
    }
}
