package com.capyjara.authorizationserver.service.dictionary;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class DictionaryValueReferenceChecker {

    private static final Map<String, List<ColumnReference>> REFERENCES = Map.of(
            "STATUS",
            List.of(
                    new ColumnReference("sys_web_user", "user_status"),
                    new ColumnReference("sys_menu", "menu_status")),
            "USER_TYPE",
            List.of(
                    new ColumnReference("sys_role", "user_type"),
                    new ColumnReference("sys_menu", "user_type"),
                    new ColumnReference("sys_user_role", "user_type")));

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    public DictionaryValueReferenceChecker(JdbcTemplate jdbcTemplate, DataSource dataSource) {
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
    }

    public boolean isReferenced(String dictCode, String dictValue) {
        for (ColumnReference reference : REFERENCES.getOrDefault(dictCode, List.of())) {
            if (!tableExists(reference.tableName())) {
                continue;
            }

            String sql = "SELECT COUNT(*) FROM `" + reference.tableName() + "` WHERE `"
                    + reference.columnName() + "` = ?";
            Long referenceCount = jdbcTemplate.queryForObject(sql, Long.class, dictValue);
            if (referenceCount != null && referenceCount > 0) {
                return true;
            }
        }
        return false;
    }

    private boolean tableExists(String expectedTableName) {
        try (var connection = dataSource.getConnection()) {
            DatabaseMetaData metadata = connection.getMetaData();
            try (ResultSet tables = metadata.getTables(connection.getCatalog(), null, "%", new String[] {"TABLE"})) {
                while (tables.next()) {
                    if (expectedTableName.equalsIgnoreCase(tables.getString("TABLE_NAME"))) {
                        return true;
                    }
                }
            }
            return false;
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to inspect dictionary value references", exception);
        }
    }

    private record ColumnReference(String tableName, String columnName) {}
}
