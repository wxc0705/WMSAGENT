package com.warehouse.service;

import com.alibaba.druid.DbType;
import com.alibaba.druid.sql.SQLUtils;
import com.alibaba.druid.sql.ast.SQLExpr;
import com.alibaba.druid.sql.ast.SQLObject;
import com.alibaba.druid.sql.ast.SQLOrderBy;
import com.alibaba.druid.sql.ast.SQLStatement;
import com.alibaba.druid.sql.ast.expr.SQLIdentifierExpr;
import com.alibaba.druid.sql.ast.expr.SQLPropertyExpr;
import com.alibaba.druid.sql.ast.statement.SQLExprTableSource;
import com.alibaba.druid.sql.ast.statement.SQLJoinTableSource;
import com.alibaba.druid.sql.ast.statement.SQLSelectGroupByClause;
import com.alibaba.druid.sql.ast.statement.SQLSelectItem;
import com.alibaba.druid.sql.ast.statement.SQLSelectOrderByItem;
import com.alibaba.druid.sql.ast.statement.SQLSelectQuery;
import com.alibaba.druid.sql.ast.statement.SQLSelectQueryBlock;
import com.alibaba.druid.sql.ast.statement.SQLSelectStatement;
import com.alibaba.druid.sql.ast.statement.SQLSubqueryTableSource;
import com.alibaba.druid.sql.ast.statement.SQLTableSource;
import com.alibaba.druid.sql.ast.statement.SQLUnionQuery;
import com.alibaba.druid.sql.parser.ParserException;
import com.warehouse.common.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * SQL 只读执行服务。
 * 该服务是 text-to-SQL 的最后一道闸：只放行单条 SELECT，并强制限制返回行数。
 */
@Service
public class SqlExecutorService {

    private static final Logger log = LoggerFactory.getLogger(SqlExecutorService.class);
    private static final int DEFAULT_QUERY_LIMIT = 50;

    private final JdbcTemplate jdbcTemplate;

    public SqlExecutorService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 执行只读查询。
     * 只允许 SELECT；执行前会统一补齐或收紧 LIMIT。
     */
    public List<Map<String, Object>> executeQuery(String sql) {
        String executableSql = normalizeSelectSql(sql);
        return executeNormalizedQuery(executableSql);
    }

    /**
     * 执行已经校验过的只读 SQL。
     */
    public List<Map<String, Object>> executeNormalizedQuery(String executableSql) {
        if (executableSql == null || executableSql.trim().isEmpty()) {
            throw new IllegalArgumentException("SQL 语句不能为空");
        }
        try {
            return jdbcTemplate.queryForList(executableSql);
        } catch (SecurityException | IllegalArgumentException e) {
            throw new BusinessException(e.getMessage());
        } catch (Exception e) {
            log.warn("Execute readonly SQL failed, sql={}", executableSql, e);
            throw new BusinessException(e.getMessage());
        }
    }

    /**
     * 规范化模型生成的 SQL：只保留单条 SELECT，并强制 LIMIT 不超过默认上限。
     */
    public void validateNormalizedQueryPlan(String executableSql) {
        if (executableSql == null || executableSql.trim().isEmpty()) {
            throw new IllegalArgumentException("SQL cannot be empty");
        }
        String sql = stripTrailingSemicolon(executableSql);
        SQLSelectStatement selectStatement = parseSingleSelectStatement(sql);
        validateSelectAgainstLiveSchema(selectStatement);
        try {
            jdbcTemplate.queryForList("EXPLAIN " + sql);
        } catch (SecurityException | IllegalArgumentException e) {
            throw new BusinessException(e.getMessage());
        } catch (Exception e) {
            log.warn("Validate readonly SQL plan failed, sql={}", executableSql, e);
            throw new BusinessException(formatDatabaseSchemaError(e, sql));
        }
    }

    public String normalizeSelectSql(String rawSql) {
        if (rawSql == null || rawSql.trim().isEmpty()) {
            throw new IllegalArgumentException("SQL 语句不能为空");
        }

        String sql = normalizeSpaces(stripCodeFence(rawSql));
        sql = stripTrailingSemicolon(sql);

        if (sql.isBlank()) {
            throw new IllegalArgumentException("SQL 语句不能为空");
        }
        if (containsSqlComment(sql)) {
            throw new SecurityException("SQL 中不允许包含注释");
        }
        if (containsMultipleStatements(rawSql)) {
            throw new SecurityException("不允许一次执行多条 SQL");
        }
        if (containsBindParameter(sql)) {
            throw new SecurityException("SQL 不允许保留 ? 或 :name 占位符，必须生成可直接执行的常量条件");
        }
        SQLSelectStatement selectStatement = parseSingleSelectStatement(sql);
        validateReadonlySelectStatement(selectStatement);
        if (containsSelectStar(sql)) {
            throw new SecurityException("禁止使用 SELECT *，请显式列出需要的字段");
        }
        if (containsUnsafeSelectFunction(sql)) {
            throw new SecurityException("SQL 不允许使用高风险函数，如 SLEEP/BENCHMARK/LOAD_FILE");
        }

        return enforceLimit(sql) + ";";
    }

    private SQLSelectStatement parseSingleSelectStatement(String sql) {
        List<SQLStatement> statements;
        try {
            statements = SQLUtils.parseStatements(sql, DbType.mysql);
        } catch (ParserException | IllegalArgumentException e) {
            throw new SecurityException("SQL 语法解析失败：" + e.getMessage());
        }
        if (statements.size() != 1) {
            throw new SecurityException("不允许一次执行多条 SQL");
        }
        SQLStatement statement = statements.get(0);
        if (!(statement instanceof SQLSelectStatement selectStatement)) {
            throw new SecurityException("只允许执行 SELECT 查询");
        }
        return selectStatement;
    }

    private void validateReadonlySelectStatement(SQLSelectStatement statement) {
        if (statement.getSelect() == null || statement.getSelect().getQuery() == null) {
            throw new SecurityException("SELECT 查询结构不完整");
        }
        validateReadonlySelectQuery(statement.getSelect().getQuery());
    }

    private void validateReadonlySelectQuery(SQLSelectQuery query) {
        if (query instanceof SQLSelectQueryBlock queryBlock) {
            if (queryBlock.getInto() != null) {
                throw new SecurityException("不允许使用 SELECT INTO");
            }
            if (queryBlock.isForUpdate() || queryBlock.isForShare()) {
                throw new SecurityException("只读查询不允许使用 FOR UPDATE/FOR SHARE 锁语句");
            }
            if (queryBlock.selectItemHasAllColumn(true)) {
                throw new SecurityException("禁止使用 SELECT *，请显式列出需要的字段");
            }
            return;
        }
        if (query instanceof SQLUnionQuery unionQuery) {
            for (SQLSelectQuery relation : unionQuery.getRelations()) {
                validateReadonlySelectQuery(relation);
            }
            return;
        }
        throw new SecurityException("不支持的 SELECT 查询结构");
    }

    /**
     * 从数据库元数据生成 schema 上下文，供模型写 SQL 前使用。
     * 会结合用户问题对表进行轻量检索，只返回最相关的表和字段。
     */
    private void validateSelectAgainstLiveSchema(SQLSelectStatement statement) {
        if (statement == null || statement.getSelect() == null || statement.getSelect().getQuery() == null) {
            return;
        }
        List<SchemaTable> tables = loadSchemaTables();
        if (tables.isEmpty()) {
            return;
        }
        Map<String, SchemaTable> schemaTables = tables.stream()
                .collect(Collectors.toMap(
                        table -> table.tableName().toLowerCase(Locale.ROOT),
                        table -> table,
                        (left, right) -> left,
                        LinkedHashMap::new
                ));
        List<Map<String, Object>> errors = validateSelectQuerySchema(
                statement.getSelect().getQuery(),
                schemaTables,
                loadSchemaRelations()
        );
        if (!errors.isEmpty()) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("errors", errors);
            payload.put("repairRules", List.of(
                    "Only reference columns that belong to the table or alias used in FROM/JOIN.",
                    "If a needed column belongs to another table, add the real join path from information_schema before selecting it.",
                    "For stock-in detail quantities use stock_in_item.quantity; for current stock use inventory.stock_num."
            ));
            throw new BusinessException("SQL_SCHEMA_VALIDATION_FAILED " + toJson(payload));
        }
    }

    private List<Map<String, Object>> validateSelectQuerySchema(SQLSelectQuery query,
                                                                Map<String, SchemaTable> schemaTables,
                                                                List<SchemaRelation> relations) {
        if (query instanceof SQLUnionQuery unionQuery) {
            List<Map<String, Object>> errors = new ArrayList<>();
            for (SQLSelectQuery relation : unionQuery.getRelations()) {
                errors.addAll(validateSelectQuerySchema(relation, schemaTables, relations));
            }
            return errors;
        }
        if (!(query instanceof SQLSelectQueryBlock queryBlock)) {
            return List.of();
        }

        SchemaBindingContext context = new SchemaBindingContext();
        collectTableBindings(queryBlock.getFrom(), context, schemaTables);
        List<Map<String, Object>> errors = new ArrayList<>(context.tableErrors());
        context.tableErrors().clear();
        if (context.aliasToTable().isEmpty()) {
            return errors;
        }

        Set<String> selectAliases = new LinkedHashSet<>();
        for (SQLSelectItem item : queryBlock.getSelectList()) {
            String alias = cleanIdentifier(item.getAlias());
            if (!alias.isBlank()) {
                selectAliases.add(alias.toLowerCase(Locale.ROOT));
            }
            validateExpressionColumns(item.getExpr(), context, schemaTables, relations, Set.of(), errors);
        }
        validateExpressionColumns(queryBlock.getWhere(), context, schemaTables, relations, Set.of(), errors);
        for (SQLExpr joinCondition : context.joinConditions()) {
            validateExpressionColumns(joinCondition, context, schemaTables, relations, Set.of(), errors);
        }

        SQLSelectGroupByClause groupBy = queryBlock.getGroupBy();
        if (groupBy != null) {
            for (SQLExpr item : groupBy.getItems()) {
                validateExpressionColumns(item, context, schemaTables, relations, selectAliases, errors);
            }
            validateExpressionColumns(groupBy.getHaving(), context, schemaTables, relations, selectAliases, errors);
        }

        SQLOrderBy orderBy = queryBlock.getOrderBy();
        if (orderBy != null) {
            for (SQLSelectOrderByItem item : orderBy.getItems()) {
                validateExpressionColumns(item.getExpr(), context, schemaTables, relations, selectAliases, errors);
            }
        }
        return errors;
    }

    private void collectTableBindings(SQLTableSource source,
                                      SchemaBindingContext context,
                                      Map<String, SchemaTable> schemaTables) {
        if (source == null) {
            return;
        }
        if (source instanceof SQLExprTableSource tableSource) {
            String tableName = cleanIdentifier(tableSource.getTableName());
            if (tableName.contains(".")) {
                tableName = tableName.substring(tableName.lastIndexOf('.') + 1);
            }
            String normalizedTable = tableName.toLowerCase(Locale.ROOT);
            String alias = cleanIdentifier(firstNonBlank(tableSource.getAlias(), tableName));
            if (!normalizedTable.isBlank()) {
                context.aliasToTable().put(normalizedTable, normalizedTable);
                if (!alias.isBlank()) {
                    context.aliasToTable().put(alias.toLowerCase(Locale.ROOT), normalizedTable);
                }
                if (!schemaTables.containsKey(normalizedTable)) {
                    context.tableErrors().add(unknownTableError(tableName, schemaTables));
                }
            }
            return;
        }
        if (source instanceof SQLJoinTableSource joinSource) {
            collectTableBindings(joinSource.getLeft(), context, schemaTables);
            collectTableBindings(joinSource.getRight(), context, schemaTables);
            if (joinSource.getCondition() != null) {
                context.joinConditions().add(joinSource.getCondition());
            }
            return;
        }
        if (source instanceof SQLSubqueryTableSource subquerySource) {
            String alias = cleanIdentifier(subquerySource.getAlias());
            if (!alias.isBlank()) {
                context.derivedAliases().add(alias.toLowerCase(Locale.ROOT));
            }
            if (subquerySource.getSelect() != null && subquerySource.getSelect().getQuery() != null) {
                context.tableErrors().addAll(validateSelectQuerySchema(
                        subquerySource.getSelect().getQuery(),
                        schemaTables,
                        List.of()
                ));
            }
        }
    }

    private void validateExpressionColumns(SQLObject object,
                                           SchemaBindingContext context,
                                           Map<String, SchemaTable> schemaTables,
                                           List<SchemaRelation> relations,
                                           Set<String> selectAliases,
                                           List<Map<String, Object>> errors) {
        if (object == null) {
            return;
        }
        List<ColumnRef> refs = new ArrayList<>();
        collectColumnRefs(object, refs);
        for (ColumnRef ref : refs) {
            validateColumnRef(ref, context, schemaTables, relations, selectAliases, errors);
        }
    }

    private void collectColumnRefs(SQLObject object, List<ColumnRef> refs) {
        if (object == null) {
            return;
        }
        if (object instanceof SQLPropertyExpr propertyExpr) {
            String owner = cleanIdentifier(propertyExpr.getOwnerName());
            String column = cleanIdentifier(propertyExpr.getSimpleName());
            if (!column.isBlank() && !"*".equals(column)) {
                refs.add(new ColumnRef(owner, column, propertyExpr.toString()));
            }
            return;
        }
        if (object instanceof SQLIdentifierExpr identifierExpr) {
            String column = cleanIdentifier(identifierExpr.getName());
            if (!column.isBlank() && !isPseudoIdentifier(column)) {
                refs.add(new ColumnRef("", column, identifierExpr.toString()));
            }
            return;
        }
        if (object instanceof SQLExpr expr) {
            for (SQLObject child : expr.getChildren()) {
                collectColumnRefs(child, refs);
            }
        }
    }

    private void validateColumnRef(ColumnRef ref,
                                   SchemaBindingContext context,
                                   Map<String, SchemaTable> schemaTables,
                                   List<SchemaRelation> relations,
                                   Set<String> selectAliases,
                                   List<Map<String, Object>> errors) {
        String column = cleanIdentifier(ref.column());
        if (column.isBlank() || isPseudoIdentifier(column)) {
            return;
        }
        String columnLower = column.toLowerCase(Locale.ROOT);
        if (ref.owner().isBlank() && selectAliases.contains(columnLower)) {
            return;
        }

        if (!ref.owner().isBlank()) {
            String owner = cleanIdentifier(ref.owner());
            if (owner.contains(".")) {
                owner = owner.substring(owner.lastIndexOf('.') + 1);
            }
            String ownerLower = owner.toLowerCase(Locale.ROOT);
            if (context.derivedAliases().contains(ownerLower)) {
                return;
            }
            String tableName = context.aliasToTable().get(ownerLower);
            if (tableName == null) {
                errors.add(unknownAliasError(ref, context, schemaTables, relations));
                return;
            }
            SchemaTable table = schemaTables.get(tableName);
            if (table == null) {
                return;
            }
            if (!tableHasColumn(table, columnLower)) {
                errors.add(columnNotInTableError(ref, table, schemaTables, context, relations));
            }
            return;
        }

        List<String> matches = context.aliasToTable().entrySet().stream()
                .filter(entry -> !context.derivedAliases().contains(entry.getKey()))
                .filter(entry -> {
                    SchemaTable table = schemaTables.get(entry.getValue());
                    return table != null && tableHasColumn(table, columnLower);
                })
                .map(entry -> entry.getKey() + "." + column)
                .distinct()
                .toList();
        if (matches.isEmpty()) {
            errors.add(unknownColumnError(ref, schemaTables, context, relations));
        } else if (matches.size() > 1) {
            errors.add(ambiguousColumnError(ref, matches, context));
        }
    }

    public String buildStructuredSchemaContext(String question, int maxChars) {
        int safeMaxChars = Math.max(1200, maxChars);
        try {
            List<SchemaTable> tables = loadSchemaTables();
            if (tables.isEmpty()) {
                return "";
            }
            List<SchemaRelation> relations = loadSchemaRelations();
            List<ScoredSchemaTable> selectedTables = selectSchemaTables(question, tables, relations);
            LinkedHashSet<String> selected = selectedTables.stream()
                    .map(item -> item.table().tableName().toLowerCase(Locale.ROOT))
                    .collect(Collectors.toCollection(LinkedHashSet::new));

            StringBuilder json = new StringBuilder();
            json.append("{\n");
            json.append("  \"source\":\"information_schema\",\n");
            json.append("  \"database\":\"").append(jsonEscape(currentDatabase())).append("\",\n");
            json.append("  \"rule\":\"Use only listed tables, columns, and valid relations. Do not invent schema.\",\n");
            json.append("  \"tables\":[\n");
            for (int i = 0; i < selectedTables.size(); i++) {
                ScoredSchemaTable scored = selectedTables.get(i);
                SchemaTable table = scored.table();
                json.append("    {\"name\":\"").append(jsonEscape(table.tableName())).append("\",")
                        .append("\"comment\":\"").append(jsonEscape(table.tableComment())).append("\",")
                        .append("\"score\":").append(scored.score()).append(",")
                        .append("\"columns\":[");
                for (int j = 0; j < table.columns().size(); j++) {
                    SchemaColumn column = table.columns().get(j);
                    if (j > 0) {
                        json.append(',');
                    }
                    json.append("{\"name\":\"").append(jsonEscape(column.columnName())).append("\",")
                            .append("\"type\":\"").append(jsonEscape(column.dataType())).append("\",")
                            .append("\"key\":\"").append(jsonEscape(column.columnKey())).append("\",")
                            .append("\"comment\":\"").append(jsonEscape(column.columnComment())).append("\"}");
                }
                json.append("]}");
                if (i < selectedTables.size() - 1) {
                    json.append(',');
                }
                json.append('\n');
            }
            json.append("  ],\n");
            json.append("  \"relations\":[\n");
            boolean firstRelation = true;
            for (SchemaRelation relation : relations) {
                String tableName = relation.tableName().toLowerCase(Locale.ROOT);
                String refTableName = relation.referencedTableName().toLowerCase(Locale.ROOT);
                if (!selected.contains(tableName) && !selected.contains(refTableName)) {
                    continue;
                }
                if (!firstRelation) {
                    json.append(",\n");
                }
                firstRelation = false;
                json.append("    {\"fromTable\":\"").append(jsonEscape(relation.tableName())).append("\",")
                        .append("\"fromColumn\":\"").append(jsonEscape(relation.columnName())).append("\",")
                        .append("\"toTable\":\"").append(jsonEscape(relation.referencedTableName())).append("\",")
                        .append("\"toColumn\":\"").append(jsonEscape(relation.referencedColumnName())).append("\"}");
            }
            json.append('\n').append("  ]\n");
            json.append("}");
            return limit(json.toString(), safeMaxChars);
        } catch (Exception e) {
            log.warn("Build structured schema context failed", e);
            return "";
        }
    }

    public String buildSchemaContext(String question, int maxChars) {
        int safeMaxChars = Math.max(1200, maxChars);
        try {
            List<SchemaTable> tables = loadSchemaTables();
            if (tables.isEmpty()) {
                return "";
            }

            List<SchemaRelation> relations = loadSchemaRelations();
            List<ScoredSchemaTable> selectedTables = selectSchemaTables(question, tables, relations);
            StringBuilder schema = new StringBuilder("当前数据库 schema（按问题检索得到的相关表和字段，模型只能使用这些表和字段）：\n");
            if (!isBlank(question)) {
                schema.append("用户问题：").append(question.trim()).append('\n');
            }
            schema.append("优先使用相关性最高的表，不要凭空猜测未列出的表或字段。\n");

            for (ScoredSchemaTable scoredTable : selectedTables) {
                String tableStr = formatTableSchema(scoredTable);
                if (schema.length() + tableStr.length() > safeMaxChars) {
                    schema.append("\n... schema 已截断（剩余表字段未列出），请只基于已提供的表和字段写 SQL。");
                    break;
                }
                schema.append(tableStr);
            }

            appendRelevantRelations(schema, relations, selectedTables);
            return limit(schema.toString(), safeMaxChars);
        } catch (Exception e) {
            log.warn("Build schema context failed", e);
            return "";
        }
    }

    private List<SchemaTable> loadSchemaTables() {
        List<Map<String, Object>> columns = jdbcTemplate.queryForList("""
                    SELECT
                        c.TABLE_NAME AS tableName,
                        COALESCE(t.TABLE_COMMENT, '') AS tableComment,
                        c.COLUMN_NAME AS columnName,
                        c.DATA_TYPE AS dataType,
                        c.COLUMN_KEY AS columnKey,
                        c.COLUMN_COMMENT AS columnComment
                    FROM information_schema.COLUMNS c
                    LEFT JOIN information_schema.TABLES t
                      ON t.TABLE_SCHEMA = c.TABLE_SCHEMA
                     AND t.TABLE_NAME = c.TABLE_NAME
                    WHERE c.TABLE_SCHEMA = DATABASE()
                    ORDER BY c.TABLE_NAME, c.ORDINAL_POSITION
                    """);
        if (columns.isEmpty()) {
            return List.of();
        }

        Map<String, SchemaTableBuilder> tableColumns = new LinkedHashMap<>();
        for (Map<String, Object> row : columns) {
            String tableName = text(row, "tableName", "TABLE_NAME");
            String tableComment = text(row, "tableComment", "TABLE_COMMENT");
            String columnName = text(row, "columnName", "COLUMN_NAME");
            String dataType = text(row, "dataType", "DATA_TYPE");
            String columnKey = text(row, "columnKey", "COLUMN_KEY");
            String columnComment = text(row, "columnComment", "COLUMN_COMMENT");
            if (tableName.isBlank() || columnName.isBlank()) {
                continue;
            }
            tableColumns.computeIfAbsent(tableName, ignored -> new SchemaTableBuilder(tableName, tableComment))
                    .addColumn(new SchemaColumn(columnName, dataType, columnKey, columnComment));
        }

        return tableColumns.values().stream()
                .map(SchemaTableBuilder::build)
                .collect(Collectors.toList());
    }

    private List<SchemaRelation> loadSchemaRelations() {
        List<Map<String, Object>> relations = jdbcTemplate.queryForList("""
                SELECT
                    TABLE_NAME AS tableName,
                    COLUMN_NAME AS columnName,
                    REFERENCED_TABLE_NAME AS referencedTableName,
                    REFERENCED_COLUMN_NAME AS referencedColumnName
                FROM information_schema.KEY_COLUMN_USAGE
                WHERE TABLE_SCHEMA = DATABASE()
                  AND REFERENCED_TABLE_NAME IS NOT NULL
                ORDER BY TABLE_NAME, COLUMN_NAME
                """);
        if (relations.isEmpty()) {
            return List.of();
        }
        List<SchemaRelation> result = new ArrayList<>();
        for (Map<String, Object> row : relations) {
            String tableName = text(row, "tableName", "TABLE_NAME");
            String columnName = text(row, "columnName", "COLUMN_NAME");
            String referencedTableName = text(row, "referencedTableName", "REFERENCED_TABLE_NAME");
            String referencedColumnName = text(row, "referencedColumnName", "REFERENCED_COLUMN_NAME");
            if (tableName.isBlank() || columnName.isBlank() || referencedTableName.isBlank() || referencedColumnName.isBlank()) {
                continue;
            }
            result.add(new SchemaRelation(tableName, columnName, referencedTableName, referencedColumnName));
        }
        return result;
    }

    private List<ScoredSchemaTable> selectSchemaTables(String question,
                                                       List<SchemaTable> tables,
                                                       List<SchemaRelation> relations) {
        if (tables == null || tables.isEmpty()) {
            return List.of();
        }
        List<ScoredSchemaTable> rankedTables = tables.stream()
                .map(table -> new ScoredSchemaTable(table, scoreSchemaTable(question, table)))
                .sorted(Comparator.comparingInt(ScoredSchemaTable::score).reversed()
                        .thenComparing(item -> item.table().tableName()))
                .collect(Collectors.toList());
        int selectedCount = Math.min(rankedTables.size(), isBlank(question) ? 10 : 8);
        LinkedHashMap<String, ScoredSchemaTable> selected = new LinkedHashMap<>();
        rankedTables.stream()
                .limit(selectedCount)
                .forEach(item -> selected.put(item.table().tableName().toLowerCase(Locale.ROOT), item));

        if (relations != null && !relations.isEmpty()) {
            Set<String> selectedNames = new LinkedHashSet<>(selected.keySet());
            for (SchemaRelation relation : relations) {
                String tableName = relation.tableName().toLowerCase(Locale.ROOT);
                String referencedTableName = relation.referencedTableName().toLowerCase(Locale.ROOT);
                if (selectedNames.contains(tableName)) {
                    addRankedSchemaTable(selected, rankedTables, referencedTableName);
                }
                if (selectedNames.contains(referencedTableName)) {
                    addRankedSchemaTable(selected, rankedTables, tableName);
                }
            }
        }
        return selected.values().stream().limit(Math.min(rankedTables.size(), selectedCount + 6)).toList();
    }

    private void addRankedSchemaTable(LinkedHashMap<String, ScoredSchemaTable> selected,
                                      List<ScoredSchemaTable> rankedTables,
                                      String tableName) {
        if (selected.containsKey(tableName)) {
            return;
        }
        rankedTables.stream()
                .filter(item -> item.table().tableName().equalsIgnoreCase(tableName))
                .findFirst()
                .ifPresent(item -> selected.put(tableName, item));
    }

    private String currentDatabase() {
        try {
            String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
            return database == null ? "" : database;
        } catch (Exception e) {
            return "";
        }
    }

    private String jsonEscape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder escaped = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) ch));
                    } else {
                        escaped.append(ch);
                    }
                }
            }
        }
        return escaped.toString();
    }

    private Map<String, Object> unknownTableError(String tableName, Map<String, SchemaTable> schemaTables) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("type", "unknown_table");
        error.put("table", tableName);
        error.put("message", "Table is not present in the live database schema.");
        error.put("availableTables", schemaTables.keySet().stream().limit(30).toList());
        return error;
    }

    private Map<String, Object> unknownAliasError(ColumnRef ref,
                                                  SchemaBindingContext context,
                                                  Map<String, SchemaTable> schemaTables,
                                                  List<SchemaRelation> relations) {
        Map<String, Object> error = new LinkedHashMap<>();
        String ownerTable = cleanIdentifier(ref.owner()).toLowerCase(Locale.ROOT);
        SchemaTable referencedTable = schemaTables.get(ownerTable);
        List<String> candidateColumns = referencedTable != null && tableHasColumn(referencedTable, cleanIdentifier(ref.column()).toLowerCase(Locale.ROOT))
                ? List.of(referencedTable.tableName() + "." + ref.column())
                : candidateColumns(ref.column(), schemaTables, 12);
        List<String> candidateTables = referencedTable != null
                ? List.of(referencedTable.tableName())
                : tableNamesFromCandidates(candidateColumns);
        List<String> joinHints = relationHints(context.fromTables(), candidateTables, relations);
        List<String> preferredCandidateColumns = preferredCandidateColumns(candidateColumns, joinHints);
        error.put("type", "unknown_table_alias");
        error.put("reference", ref.text());
        error.put("owner", ref.owner());
        error.put("column", ref.column());
        error.put("message", "The qualifier before the column does not match any FROM/JOIN table or alias.");
        error.put("fromAliases", context.aliasToTable());
        if (referencedTable != null) {
            error.put("missingTable", referencedTable.tableName());
            error.put("message", "The qualifier is a real table name, but that table is not present in FROM/JOIN. Add the table with a real join before using this column.");
        }
        error.put("preferredCandidateColumns", preferredCandidateColumns);
        error.put("candidateColumnsInSchema", candidateColumns);
        error.put("joinHints", joinHints);
        error.put("candidateTableSchemas", candidateTableSchemas(
                candidateTables.isEmpty() ? tableNamesFromCandidates(candidateColumns) : candidateTables,
                schemaTables
        ));
        return error;
    }

    private Map<String, Object> columnNotInTableError(ColumnRef ref,
                                                      SchemaTable table,
                                                      Map<String, SchemaTable> schemaTables,
                                                      SchemaBindingContext context,
                                                      List<SchemaRelation> relations) {
        List<String> candidateColumns = candidateColumns(ref.column(), schemaTables, 12);
        List<String> joinHints = relationHints(context.fromTables(), tableNamesFromCandidates(candidateColumns), relations);
        List<String> preferredCandidateColumns = preferredCandidateColumns(candidateColumns, joinHints);
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("type", "column_not_in_table");
        error.put("reference", ref.text());
        error.put("table", table.tableName());
        error.put("missingColumn", ref.column());
        error.put("message", "The referenced column does not belong to the referenced table or alias.");
        error.put("availableColumnsOnTable", table.columns().stream().map(SchemaColumn::columnName).limit(40).toList());
        error.put("preferredCandidateColumns", preferredCandidateColumns);
        error.put("candidateColumnsInSchema", candidateColumns);
        error.put("joinHints", joinHints);
        error.put("candidateTableSchemas", candidateTableSchemas(
                tableNamesFromCandidates(preferredCandidateColumns.isEmpty() ? candidateColumns : preferredCandidateColumns),
                schemaTables
        ));
        return error;
    }

    private Map<String, Object> unknownColumnError(ColumnRef ref,
                                                   Map<String, SchemaTable> schemaTables,
                                                   SchemaBindingContext context,
                                                   List<SchemaRelation> relations) {
        List<String> candidateColumns = candidateColumns(ref.column(), schemaTables, 12);
        List<String> joinHints = relationHints(context.fromTables(), tableNamesFromCandidates(candidateColumns), relations);
        List<String> preferredCandidateColumns = preferredCandidateColumns(candidateColumns, joinHints);
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("type", "unknown_column_in_from_scope");
        error.put("reference", ref.text());
        error.put("missingColumn", ref.column());
        error.put("message", "The column is not available from any table currently listed in FROM/JOIN.");
        error.put("fromTables", context.fromTables());
        error.put("fromAliases", context.aliasToTable());
        error.put("preferredCandidateColumns", preferredCandidateColumns);
        error.put("candidateColumnsInSchema", candidateColumns);
        error.put("joinHints", joinHints);
        error.put("candidateTableSchemas", candidateTableSchemas(
                tableNamesFromCandidates(preferredCandidateColumns.isEmpty() ? candidateColumns : preferredCandidateColumns),
                schemaTables
        ));
        return error;
    }

    private Map<String, Object> ambiguousColumnError(ColumnRef ref, List<String> matches, SchemaBindingContext context) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("type", "ambiguous_column");
        error.put("reference", ref.text());
        error.put("column", ref.column());
        error.put("message", "The unqualified column exists in more than one FROM/JOIN table; qualify it with the intended alias.");
        error.put("matchingColumns", matches);
        error.put("fromAliases", context.aliasToTable());
        return error;
    }

    private List<String> candidateColumns(String columnName, Map<String, SchemaTable> schemaTables, int limit) {
        String needle = cleanIdentifier(columnName).toLowerCase(Locale.ROOT);
        if (needle.isBlank()) {
            return List.of();
        }
        List<String> exact = new ArrayList<>();
        List<String> fuzzy = new ArrayList<>();
        for (SchemaTable table : schemaTables.values()) {
            for (SchemaColumn column : table.columns()) {
                String current = column.columnName().toLowerCase(Locale.ROOT);
                String qualified = table.tableName() + "." + column.columnName();
                if (current.equals(needle)) {
                    exact.add(qualified);
                } else if (!"id".equals(current) && (current.contains(needle) || needle.contains(current) || shareNameToken(current, needle))) {
                    fuzzy.add(qualified);
                }
            }
        }
        if (!exact.isEmpty()) {
            return exact.stream().distinct().limit(limit).toList();
        }
        return fuzzy.stream().distinct().limit(limit).toList();
    }

    private List<String> preferredCandidateColumns(List<String> candidateColumns, List<String> joinHints) {
        if (candidateColumns == null || candidateColumns.isEmpty() || joinHints == null || joinHints.isEmpty()) {
            return List.of();
        }
        Set<String> joinTables = new LinkedHashSet<>();
        for (String hint : joinHints) {
            for (String side : hint.split("->")) {
                String clean = side.trim();
                int dot = clean.indexOf('.');
                if (dot > 0) {
                    joinTables.add(clean.substring(0, dot).toLowerCase(Locale.ROOT));
                }
            }
        }
        return candidateColumns.stream()
                .filter(item -> item != null && item.contains("."))
                .filter(item -> joinTables.contains(item.substring(0, item.indexOf('.')).toLowerCase(Locale.ROOT)))
                .distinct()
                .toList();
    }

    private List<Map<String, Object>> candidateTableSchemas(List<String> tableNames,
                                                            Map<String, SchemaTable> schemaTables) {
        if (tableNames == null || tableNames.isEmpty() || schemaTables == null || schemaTables.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (String tableName : tableNames.stream().distinct().limit(4).toList()) {
            SchemaTable table = schemaTables.get(tableName.toLowerCase(Locale.ROOT));
            if (table == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("table", table.tableName());
            item.put("columns", table.columns().stream().map(SchemaColumn::columnName).toList());
            result.add(item);
        }
        return result;
    }

    private List<String> tableNamesFromCandidates(List<String> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        return candidates.stream()
                .filter(item -> item != null && item.contains("."))
                .map(item -> item.substring(0, item.indexOf('.')).toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
    }

    private List<String> relationHints(List<String> fromTables,
                                       List<String> candidateTables,
                                       List<SchemaRelation> relations) {
        if (fromTables == null || fromTables.isEmpty() || candidateTables == null || candidateTables.isEmpty()
                || relations == null || relations.isEmpty()) {
            return List.of();
        }
        Set<String> from = fromTables.stream().map(item -> item.toLowerCase(Locale.ROOT)).collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> candidates = candidateTables.stream().map(item -> item.toLowerCase(Locale.ROOT)).collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> hints = new ArrayList<>();
        for (SchemaRelation relation : relations) {
            String table = relation.tableName().toLowerCase(Locale.ROOT);
            String refTable = relation.referencedTableName().toLowerCase(Locale.ROOT);
            if ((from.contains(table) && candidates.contains(refTable)) || (candidates.contains(table) && from.contains(refTable))) {
                hints.add(relation.tableName() + "." + relation.columnName()
                        + " -> " + relation.referencedTableName() + "." + relation.referencedColumnName());
            }
        }
        return hints.stream().distinct().limit(12).toList();
    }

    private boolean tableHasColumn(SchemaTable table, String columnLower) {
        if (table == null || columnLower == null || columnLower.isBlank()) {
            return false;
        }
        for (SchemaColumn column : table.columns()) {
            if (column.columnName().equalsIgnoreCase(columnLower)) {
                return true;
            }
        }
        return false;
    }

    private boolean shareNameToken(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        for (String token : left.split("_+")) {
            if (token.length() >= 4 && right.contains(token)) {
                return true;
            }
        }
        for (String token : right.split("_+")) {
            if (token.length() >= 4 && left.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private String cleanIdentifier(String identifier) {
        if (identifier == null) {
            return "";
        }
        String value = identifier.trim();
        while ((value.startsWith("`") && value.endsWith("`"))
                || (value.startsWith("\"") && value.endsWith("\""))
                || (value.startsWith("'") && value.endsWith("'"))) {
            value = value.substring(1, value.length() - 1).trim();
        }
        return value;
    }

    private boolean isPseudoIdentifier(String value) {
        if (value == null || value.isBlank()) {
            return true;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        return Set.of("true", "false", "null").contains(lower);
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private String formatDatabaseSchemaError(Exception error, String sql) {
        SQLException sqlException = findSqlException(error);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "database_plan_error");
        payload.put("sql", sql);
        if (sqlException != null) {
            payload.put("sqlState", sqlException.getSQLState());
            payload.put("errorCode", sqlException.getErrorCode());
            payload.put("message", sqlException.getMessage());
        } else {
            payload.put("message", error == null ? "" : error.getMessage());
        }
        payload.put("repairRules", List.of(
                "Use the structured schema candidates and only select real columns.",
                "Qualify columns with table aliases when joining tables.",
                "If the needed field belongs to a missing table, add the real join path before using it."
        ));
        return "SQL_SCHEMA_VALIDATION_FAILED " + toJson(payload);
    }

    private SQLException findSqlException(Throwable error) {
        Throwable cursor = error;
        while (cursor != null) {
            if (cursor instanceof SQLException sqlException) {
                return sqlException;
            }
            cursor = cursor.getCause();
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private String toJson(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String text) {
            return "\"" + jsonEscape(text) + "\"";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        if (value instanceof Map<?, ?> map) {
            StringBuilder json = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    json.append(',');
                }
                first = false;
                json.append(toJson(String.valueOf(entry.getKey()))).append(':').append(toJson(entry.getValue()));
            }
            return json.append('}').toString();
        }
        if (value instanceof Iterable<?> iterable) {
            StringBuilder json = new StringBuilder("[");
            boolean first = true;
            for (Object item : iterable) {
                if (!first) {
                    json.append(',');
                }
                first = false;
                json.append(toJson(item));
            }
            return json.append(']').toString();
        }
        return toJson(String.valueOf(value));
    }

    private String formatTableSchema(ScoredSchemaTable scoredTable) {
        StringBuilder sb = new StringBuilder();
        SchemaTable table = scoredTable.table();
        sb.append("\n表 ").append(table.tableName());
        if (!isBlank(table.tableComment())) {
            sb.append("（").append(table.tableComment().trim()).append("）");
        }
        sb.append(":\n");
        for (SchemaColumn column : table.columns()) {
            sb.append("- ")
                    .append(column.columnName())
                    .append(" ")
                    .append(column.dataType());
            if (!isBlank(column.columnKey())) {
                sb.append(" ").append(column.columnKey());
            }
            if (!isBlank(column.columnComment())) {
                sb.append("，").append(column.columnComment().trim());
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private void appendRelevantRelations(StringBuilder schema, List<SchemaRelation> relations, List<ScoredSchemaTable> selectedTables) {
        if (relations.isEmpty() || selectedTables.isEmpty()) {
            return;
        }
        LinkedHashSet<String> selected = selectedTables.stream()
                .map(item -> item.table().tableName().toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        StringBuilder relationBlock = new StringBuilder();
        for (SchemaRelation relation : relations) {
            String tableName = relation.tableName().toLowerCase(Locale.ROOT);
            String referencedTableName = relation.referencedTableName().toLowerCase(Locale.ROOT);
            if (!selected.contains(tableName) && !selected.contains(referencedTableName)) {
                continue;
            }
            relationBlock.append("- ")
                    .append(relation.tableName())
                    .append('.')
                    .append(relation.columnName())
                    .append(" -> ")
                    .append(relation.referencedTableName())
                    .append('.')
                    .append(relation.referencedColumnName())
                    .append('\n');
        }
        if (!relationBlock.isEmpty()) {
            schema.append("\n外键关系：\n").append(relationBlock);
        }
    }

    private int scoreSchemaTable(String question, SchemaTable table) {
        String lowerQuestion = normalizeForSchema(question);
        String tableName = normalizeForSchema(table.tableName());
        String tableComment = normalizeForSchema(table.tableComment());
        int score = baseTablePriority(table.tableName());

        score += keywordScore(lowerQuestion, tableName) * 8;
        score += keywordScore(lowerQuestion, tableComment) * 4;

        for (SchemaColumn column : table.columns()) {
            score += keywordScore(lowerQuestion, normalizeForSchema(column.columnName())) * 2;
            score += keywordScore(lowerQuestion, normalizeForSchema(column.columnComment())) * 2;
        }
        return score;
    }

    private int baseTablePriority(String tableName) {
        String name = tableName == null ? "" : tableName.toLowerCase(Locale.ROOT);
        return switch (name) {
            case "inventory" -> 20;
            case "inventory_flow" -> 18;
            case "product" -> 17;
            case "warehouse" -> 16;
            case "location" -> 15;
            case "sales_order_item" -> 17;
            case "sales_order" -> 16;
            case "purchase_order_item" -> 16;
            case "purchase_order" -> 15;
            case "stock_in_item" -> 16;
            case "stock_in" -> 15;
            case "stock_out_item" -> 16;
            case "stock_out" -> 15;
            case "inventory_transfer_item" -> 14;
            case "stock_take_item" -> 14;
            case "customer" -> 14;
            case "supplier" -> 14;
            default -> 6;
        };
    }

    private int keywordScore(String question, String keyword) {
        if (isBlank(question) || isBlank(keyword)) {
            return 0;
        }
        int count = 0;
        int index = question.indexOf(keyword);
        while (index >= 0) {
            count++;
            index = question.indexOf(keyword, index + keyword.length());
        }
        return count;
    }

    private String normalizeForSchema(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().toLowerCase(Locale.ROOT).replace(" ", "");
    }

    private boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private String enforceLimit(String sql) {
        int limitIndex = findTopLevelKeyword(sql, "LIMIT");
        if (limitIndex < 0) {
            return sql + " LIMIT " + DEFAULT_QUERY_LIMIT;
        }

        String head = sql.substring(0, limitIndex).trim();
        String limitClause = sql.substring(limitIndex);
        LimitClause requestedLimit = parseLimitClause(limitClause);
        int safeLimit = Math.max(1, Math.min(requestedLimit.rowCount(), DEFAULT_QUERY_LIMIT));
        if (requestedLimit.offset() == null) {
            return head + " LIMIT " + safeLimit;
        }
        return head + " LIMIT " + requestedLimit.offset() + ", " + safeLimit;
    }

    private LimitClause parseLimitClause(String limitClause) {
        String afterLimit = limitClause.trim();
        if (afterLimit.toUpperCase(Locale.ROOT).startsWith("LIMIT")) {
            afterLimit = afterLimit.substring(5).trim();
        }
        String upper = afterLimit.toUpperCase(Locale.ROOT);
        int offsetKeywordIndex = upper.indexOf(" OFFSET ");
        if (offsetKeywordIndex >= 0) {
            int rowCount = leadingPositiveInt(afterLimit.substring(0, offsetKeywordIndex), DEFAULT_QUERY_LIMIT);
            int offset = leadingPositiveInt(afterLimit.substring(offsetKeywordIndex + " OFFSET ".length()), 0);
            return new LimitClause(offset, rowCount);
        }
        int commaIndex = afterLimit.indexOf(',');
        if (commaIndex >= 0) {
            int offset = leadingPositiveInt(afterLimit.substring(0, commaIndex), 0);
            int rowCount = leadingPositiveInt(afterLimit.substring(commaIndex + 1), DEFAULT_QUERY_LIMIT);
            return new LimitClause(offset, rowCount);
        }
        return new LimitClause(null, leadingPositiveInt(afterLimit, DEFAULT_QUERY_LIMIT));
    }

    private int leadingPositiveInt(String text, int defaultValue) {
        if (text == null) {
            return defaultValue;
        }
        String trimmed = text.trim();
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            } else if (!digits.isEmpty()) {
                break;
            } else if (!Character.isWhitespace(c)) {
                return defaultValue;
            }
        }
        if (digits.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(digits.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private boolean containsSqlComment(String sql) {
        String masked = maskSqlQuotedParts(sql);
        return masked.contains("--") || masked.contains("#") || masked.contains("/*") || masked.contains("*/");
    }

    private boolean containsMultipleStatements(String sql) {
        String clean = stripCodeFence(sql).trim();
        String masked = maskSqlQuotedParts(clean);
        int firstSemicolon = masked.indexOf(';');
        if (firstSemicolon < 0) {
            return false;
        }
        for (int i = firstSemicolon + 1; i < masked.length(); i++) {
            if (!Character.isWhitespace(masked.charAt(i))) {
                return true;
            }
        }
        return masked.substring(0, firstSemicolon).indexOf(';') >= 0;
    }

    private boolean containsBindParameter(String sql) {
        String masked = maskSqlQuotedParts(sql);
        for (int i = 0; i < masked.length(); i++) {
            char c = masked.charAt(i);
            if (c == '?') {
                return true;
            }
            if (c == ':' && i + 1 < masked.length()) {
                char next = masked.charAt(i + 1);
                if (Character.isLetter(next) || next == '_') {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean containsUnsafeSelectFunction(String sql) {
        String masked = maskSqlQuotedParts(sql).toLowerCase(Locale.ROOT);
        for (String functionName : Set.of("sleep", "benchmark", "load_file")) {
            if (containsFunctionCall(masked, functionName)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsFunctionCall(String lowerSql, String functionName) {
        int index = lowerSql.indexOf(functionName);
        while (index >= 0) {
            boolean leftBound = index == 0 || !isIdentChar(lowerSql.charAt(index - 1));
            int end = index + functionName.length();
            int cursor = end;
            while (cursor < lowerSql.length() && Character.isWhitespace(lowerSql.charAt(cursor))) {
                cursor++;
            }
            boolean rightCall = cursor < lowerSql.length() && lowerSql.charAt(cursor) == '(';
            if (leftBound && rightCall) {
                return true;
            }
            index = lowerSql.indexOf(functionName, end);
        }
        return false;
    }

    private boolean isIdentChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private String stripCodeFence(String sql) {
        String trimmed = sql.trim();
        if (trimmed.startsWith("```")) {
            int idx = trimmed.indexOf('\n');
            trimmed = idx > 0 ? trimmed.substring(idx + 1).trim() : trimmed.substring(3).trim();
        }
        if (trimmed.endsWith("```")) {
            trimmed = trimmed.substring(0, trimmed.length() - 3).trim();
        }
        return trimmed;
    }

    private String stripTrailingSemicolon(String sql) {
        if (sql == null) return "";
        String trimmed = sql.trim();
        return trimmed.endsWith(";") ? trimmed.substring(0, trimmed.length() - 1).trim() : trimmed;
    }

    private String normalizeSpaces(String sql) {
        StringBuilder sb = new StringBuilder(sql.length());
        boolean lastWasSpace = false;
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inBacktick = false;
        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            if (inSingleQuote) {
                sb.append(c);
                if (c == '\'' && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                    sb.append(sql.charAt(++i));
                } else if (c == '\'' && !isBackslashEscaped(sql, i)) {
                    inSingleQuote = false;
                }
                continue;
            }
            if (inDoubleQuote) {
                sb.append(c);
                if (c == '"' && i + 1 < sql.length() && sql.charAt(i + 1) == '"') {
                    sb.append(sql.charAt(++i));
                } else if (c == '"' && !isBackslashEscaped(sql, i)) {
                    inDoubleQuote = false;
                }
                continue;
            }
            if (inBacktick) {
                sb.append(c);
                if (c == '`') {
                    inBacktick = false;
                }
                continue;
            }
            if (c == '\'') {
                sb.append(c);
                inSingleQuote = true;
                lastWasSpace = false;
                continue;
            }
            if (c == '"') {
                sb.append(c);
                inDoubleQuote = true;
                lastWasSpace = false;
                continue;
            }
            if (c == '`') {
                sb.append(c);
                inBacktick = true;
                lastWasSpace = false;
                continue;
            }
            if (Character.isWhitespace(c)) {
                if (!lastWasSpace) {
                    sb.append(' ');
                    lastWasSpace = true;
                }
            } else {
                sb.append(c);
                lastWasSpace = false;
            }
        }
        return sb.toString().trim();
    }

    private boolean containsSelectStar(String sql) {
        String upperSql = maskSqlQuotedParts(sql).toUpperCase(Locale.ROOT);
        if (upperSql.matches("(?s).*\\bSELECT\\s+(DISTINCT\\s+|ALL\\s+|STRAIGHT_JOIN\\s+|SQL_CALC_FOUND_ROWS\\s+)*\\*.*")) {
            return true;
        }
        int idx = upperSql.indexOf(".*");
        if (idx < 0) return false;
        return idx > 0 && (Character.isLetterOrDigit(upperSql.charAt(idx - 1)) || upperSql.charAt(idx - 1) == '_');
    }

    private String maskSqlQuotedParts(String sql) {
        if (sql == null || sql.isEmpty()) {
            return "";
        }
        StringBuilder masked = new StringBuilder(sql.length());
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inBacktick = false;
        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            if (inSingleQuote) {
                masked.append(' ');
                if (c == '\'' && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                    masked.append(' ');
                    i++;
                } else if (c == '\'' && !isBackslashEscaped(sql, i)) {
                    inSingleQuote = false;
                }
                continue;
            }
            if (inDoubleQuote) {
                masked.append(' ');
                if (c == '"' && i + 1 < sql.length() && sql.charAt(i + 1) == '"') {
                    masked.append(' ');
                    i++;
                } else if (c == '"' && !isBackslashEscaped(sql, i)) {
                    inDoubleQuote = false;
                }
                continue;
            }
            if (inBacktick) {
                masked.append(' ');
                if (c == '`') {
                    inBacktick = false;
                }
                continue;
            }
            if (c == '\'') {
                masked.append(' ');
                inSingleQuote = true;
            } else if (c == '"') {
                masked.append(' ');
                inDoubleQuote = true;
            } else if (c == '`') {
                masked.append(' ');
                inBacktick = true;
            } else {
                masked.append(c);
            }
        }
        return masked.toString();
    }

    private boolean isBackslashEscaped(String text, int index) {
        int slashCount = 0;
        for (int i = index - 1; i >= 0 && text.charAt(i) == '\\'; i--) {
            slashCount++;
        }
        return slashCount % 2 == 1;
    }

    private int findTopLevelKeyword(String sql, String keyword) {
        int depth = 0;
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inBacktick = false;
        String upperSql = maskSqlQuotedParts(sql).toUpperCase(Locale.ROOT);
        String upperKeyword = keyword.toUpperCase();
        for (int i = 0; i <= upperSql.length() - upperKeyword.length(); i++) {
            char ch = upperSql.charAt(i);
            if (ch == '\'' && !inDoubleQuote && !inBacktick) {
                inSingleQuote = !inSingleQuote;
                continue;
            }
            if (ch == '"' && !inSingleQuote && !inBacktick) {
                inDoubleQuote = !inDoubleQuote;
                continue;
            }
            if (ch == '`' && !inSingleQuote && !inDoubleQuote) {
                inBacktick = !inBacktick;
                continue;
            }
            if (inSingleQuote || inDoubleQuote || inBacktick) {
                continue;
            }
            if (ch == '(') {
                depth++;
                continue;
            }
            if (ch == ')' && depth > 0) {
                depth--;
                continue;
            }
            if (depth == 0
                    && upperSql.startsWith(upperKeyword, i)
                    && isWordBoundary(upperSql, i - 1)
                    && isWordBoundary(upperSql, i + upperKeyword.length())) {
                return i;
            }
        }
        return -1;
    }

    private boolean isWordBoundary(String text, int index) {
        if (index < 0 || index >= text.length()) {
            return true;
        }
        char ch = text.charAt(index);
        return !Character.isLetterOrDigit(ch) && ch != '_';
    }

    private String text(Map<String, Object> row, String primaryKey, String fallbackKey) {
        Object value = row.get(primaryKey);
        if (value == null) {
            value = row.get(fallbackKey);
        }
        return value == null ? "" : String.valueOf(value).trim();
    }

    private String limit(String value, int maxChars) {
        if (value == null || value.length() <= maxChars) {
            return value == null ? "" : value;
        }
        return value.substring(0, maxChars) + "\n... schema 已截断，请只基于已提供字段写 SQL。";
    }

    private record SchemaBindingContext(Map<String, String> aliasToTable,
                                        Set<String> derivedAliases,
                                        List<SQLExpr> joinConditions,
                                        List<Map<String, Object>> tableErrors) {
        private SchemaBindingContext {
            aliasToTable = aliasToTable == null ? new LinkedHashMap<>() : aliasToTable;
            derivedAliases = derivedAliases == null ? new LinkedHashSet<>() : derivedAliases;
            joinConditions = joinConditions == null ? new ArrayList<>() : joinConditions;
            tableErrors = tableErrors == null ? new ArrayList<>() : tableErrors;
        }

        private SchemaBindingContext() {
            this(new LinkedHashMap<>(), new LinkedHashSet<>(), new ArrayList<>(), new ArrayList<>());
        }

        private List<String> fromTables() {
            return aliasToTable.values().stream().distinct().toList();
        }
    }

    private record ColumnRef(String owner,
                             String column,
                             String text) {
        private ColumnRef {
            owner = owner == null ? "" : owner;
            column = column == null ? "" : column;
            text = text == null ? "" : text;
        }
    }

    private record SchemaColumn(String columnName,
                                String dataType,
                                String columnKey,
                                String columnComment) {
    }

    private record SchemaTable(String tableName,
                               String tableComment,
                               List<SchemaColumn> columns) {
    }

    private record SchemaRelation(String tableName,
                                 String columnName,
                                 String referencedTableName,
                                 String referencedColumnName) {
    }

    private record ScoredSchemaTable(SchemaTable table, int score) {
    }

    private record LimitClause(Integer offset, int rowCount) {
    }

    private static final class SchemaTableBuilder {
        private final String tableName;
        private final String tableComment;
        private final List<SchemaColumn> columns = new ArrayList<>();

        private SchemaTableBuilder(String tableName, String tableComment) {
            this.tableName = tableName;
            this.tableComment = tableComment;
        }

        private void addColumn(SchemaColumn column) {
            columns.add(column);
        }

        private SchemaTable build() {
            return new SchemaTable(tableName, tableComment, List.copyOf(columns));
        }
    }
}
