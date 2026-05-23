package com.hadoop.manager.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.sql.*;
import java.util.*;

/**
 * Hive 元数据服务 — 直接读取 Hive Metastore（MySQL），不走 HiveServer2 JDBC
 *
 * 元数据查询走 Metastore DB，比通过 HiveServer2 的 SHOW/DESCRIBE 快 10x+
 * 数据预览仍通过 HiveServer2 JDBC
 */
@Slf4j
@Service
public class HiveMetaService {

    // ==================== Metastore 数据库（MySQL，存元数据） ====================
    @Value("${hive.metastore.jdbc-url:jdbc:mysql://192.168.2.109:3306/hive?useSSL=false&allowPublicKeyRetrieval=true}")
    private String metaUrl;

    @Value("${hive.metastore.jdbc-user:root}")
    private String metaUser;

    @Value("${hive.metastore.jdbc-password:qq981997@.}")
    private String metaPassword;

    // ==================== HiveServer2（用于数据预览） ====================
    @Value("${hive.server2.jdbc-url:jdbc:hive2://192.168.2.109:10000/}")
    private String hs2Url;

    // ----------------------------------------------------------------
    // 元数据查询（Metastore DB）
    // ----------------------------------------------------------------

    public List<Map<String, String>> getDatabases() {
        List<Map<String, String>> result = new ArrayList<>();
        String sql = "SELECT DB_ID, NAME, `DESC` FROM dbs ORDER BY NAME";
        try (Connection conn = getMetaConn();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                Map<String, String> row = new LinkedHashMap<>();
                row.put("name", rs.getString("NAME"));
                row.put("comment", rs.getString("DESC") != null ? rs.getString("DESC") : "");
                result.add(row);
            }
        } catch (SQLException e) {
            log.error("Metastore query databases failed: {}", e.getMessage());
        }
        return result;
    }

    public List<Map<String, String>> getTables(String database) {
        List<Map<String, String>> result = new ArrayList<>();
        String sql = "SELECT t.TBL_ID, t.TBL_NAME, t.TBL_TYPE, t.OWNER " +
                     "FROM tbls t JOIN dbs d ON t.DB_ID = d.DB_ID " +
                     "WHERE d.NAME = ? ORDER BY t.TBL_NAME";
        try (Connection conn = getMetaConn();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, database);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, String> row = new LinkedHashMap<>();
                    row.put("name", rs.getString("TBL_NAME"));
                    row.put("type", rs.getString("TBL_TYPE"));
                    row.put("owner", rs.getString("OWNER") != null ? rs.getString("OWNER") : "");
                    result.add(row);
                }
            }
        } catch (SQLException e) {
            log.error("Metastore query tables for {} failed: {}", database, e.getMessage());
        }
        return result;
    }

    public List<Map<String, String>> getColumns(String database, String table) {
        List<Map<String, String>> columnList = new ArrayList<>();
        // 通过 tbls → sds → columns_v2 链路获取字段
        String sql = "SELECT c.COLUMN_NAME, c.TYPE_NAME, c.COMMENT, c.INTEGER_IDX " +
                     "FROM tbls t " +
                     "JOIN dbs d ON t.DB_ID = d.DB_ID " +
                     "JOIN sds s ON t.SD_ID = s.SD_ID " +
                     "JOIN columns_v2 c ON s.CD_ID = c.CD_ID " +
                     "WHERE d.NAME = ? AND t.TBL_NAME = ? " +
                     "ORDER BY c.INTEGER_IDX";
        try (Connection conn = getMetaConn();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, database);
            ps.setString(2, table);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, String> col = new LinkedHashMap<>();
                    col.put("name", rs.getString("COLUMN_NAME"));
                    col.put("type", rs.getString("TYPE_NAME"));
                    col.put("comment", rs.getString("COMMENT") != null ? rs.getString("COMMENT") : "");
                    columnList.add(col);
                }
            }
        } catch (SQLException e) {
            log.error("Metastore query columns for {}.{} failed: {}.{}", database, table, e.getMessage());
        }

        // 如果通过 sds 链路没查到，尝试通过 cds 直连（兼容某些 Hive 版本）
        if (columnList.isEmpty()) {
            log.warn("Using fallback: direct cds query for {}.{}", database, table);
            String fallbackSql = "SELECT c.COLUMN_NAME, c.TYPE_NAME, c.COMMENT, c.INTEGER_IDX " +
                                 "FROM tbls t " +
                                 "JOIN dbs d ON t.DB_ID = d.DB_ID " +
                                 "JOIN sds s ON t.SD_ID = s.SD_ID " +
                                 "JOIN cds cd ON s.CD_ID = cd.CD_ID " +
                                 "JOIN columns_v2 c ON cd.CD_ID = c.CD_ID " +
                                 "WHERE d.NAME = ? AND t.TBL_NAME = ? " +
                                 "ORDER BY c.INTEGER_IDX";
            try (Connection conn = getMetaConn();
                 PreparedStatement ps = conn.prepareStatement(fallbackSql)) {
                ps.setString(1, database);
                ps.setString(2, table);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, String> col = new LinkedHashMap<>();
                        col.put("name", rs.getString("COLUMN_NAME"));
                        col.put("type", rs.getString("TYPE_NAME"));
                        col.put("comment", rs.getString("COMMENT") != null ? rs.getString("COMMENT") : "");
                        columnList.add(col);
                    }
                }
            } catch (SQLException e2) {
                log.error("Fallback column query also failed: {}", e2.getMessage());
            }
        }

        return columnList;
    }

    // ----------------------------------------------------------------
    // 数据预览（HiveServer2 JDBC）
    // ----------------------------------------------------------------

    public List<Map<String, Object>> previewData(String database, String table, int limit) {
        List<Map<String, Object>> rows = new ArrayList<>();
        String sql = "SELECT * FROM " + safeName(database) + "." + safeName(table) + " LIMIT " + Math.min(limit, 100);
        try (Connection conn = DriverManager.getConnection(hs2Url, "", "");
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            ResultSetMetaData meta = rs.getMetaData();
            int cols = meta.getColumnCount();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= cols; i++) {
                    row.put(meta.getColumnName(i), rs.getObject(i));
                }
                rows.add(row);
            }
        } catch (SQLException e) {
            log.error("HiveServer2 preview failed: {}", e.getMessage());
        }
        return rows;
    }

    // ----------------------------------------------------------------
    // 内部工具
    // ----------------------------------------------------------------

    private Connection getMetaConn() throws SQLException {
        return DriverManager.getConnection(metaUrl, metaUser, metaPassword);
    }

    private String safeName(String name) {
        if (name == null || name.isEmpty()) return "";
        return "`" + name.replace("`", "``") + "`";
    }
}
