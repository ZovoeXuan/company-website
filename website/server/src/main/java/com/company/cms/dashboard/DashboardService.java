package com.company.cms.dashboard;

import com.company.cms.system.RoleCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作台数据。按角色裁剪：编辑只能看到内容相关统计与最近发布，不接触客户线索与账号。
 */
@Service
public class DashboardService {

    private final JdbcTemplate jdbc;

    public DashboardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public DashboardResponse load(RoleCode role) {
        Map<String, Long> byType = new LinkedHashMap<>();
        long published = 0L;
        long drafts = 0L;

        // 单次条件聚合查询同时汇总各类型数量、已发布数与待发布修改数
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT content_type,
                       COUNT(*) AS total,
                       SUM(CASE WHEN publication_status = 'PUBLISHED' THEN 1 ELSE 0 END) AS pub_cnt,
                       SUM(CASE WHEN publication_status <> 'PUBLISHED'
                                  OR published_version IS NULL
                                  OR draft_version <> published_version THEN 1 ELSE 0 END) AS draft_cnt
                  FROM cms_content
                 WHERE deleted = 0
                 GROUP BY content_type
                 ORDER BY content_type
                """);
        for (Map<String, Object> row : rows) {
            byType.put(String.valueOf(row.get("content_type")),
                    ((Number) row.get("total")).longValue());
            published += ((Number) row.get("pub_cnt")).longValue();
            drafts += ((Number) row.get("draft_cnt")).longValue();
        }

        List<DashboardResponse.RecentPublication> recentPublished = jdbc.query("""
                SELECT id, content_type, published_title, published_version, published_at
                  FROM cms_content
                 WHERE deleted = 0 AND publication_status = 'PUBLISHED' AND published_at IS NOT NULL
                 ORDER BY published_at DESC, id DESC
                 LIMIT 8
                """, (rs, rowNum) -> {
            LocalDateTime pubAt = rs.getObject("published_at", LocalDateTime.class);
            Object verObj = rs.getObject("published_version");
            Integer ver = verObj == null ? null : ((Number) verObj).intValue();
            return new DashboardResponse.RecentPublication(
                    String.valueOf(rs.getLong("id")),
                    rs.getString("content_type"),
                    rs.getString("published_title") == null ? "" : rs.getString("published_title"),
                    ver,
                    pubAt == null ? null : pubAt.atOffset(ZoneOffset.UTC).toString()
            );
        });

        if (role != RoleCode.ADMIN) {
            return new DashboardResponse(published, drafts, byType, null, null, recentPublished);
        }

        long pendingLeads = count("SELECT COUNT(*) FROM cms_lead WHERE status = 'NEW'");
        long userCount = count("SELECT COUNT(*) FROM sys_user WHERE enabled = 1");
        return new DashboardResponse(published, drafts, byType, pendingLeads, userCount, recentPublished);
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }
}
