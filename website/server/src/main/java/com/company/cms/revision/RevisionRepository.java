package com.company.cms.revision;

import com.company.cms.common.UtcTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class RevisionRepository {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public RevisionRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    private final RowMapper<RevisionRow> mapper = (rs, rowNum) -> new RevisionRow(
            rs.getLong("id"),
            rs.getString("target_kind"),
            rs.getLong("target_id"),
            rs.getString("target_key"),
            rs.getInt("version_no"),
            rs.getString("title"),
            readJson(rs.getString("snapshot_json")),
            rs.getObject("published_by") == null ? null : rs.getLong("published_by"),
            rs.getString("published_by_name"),
            rs.getObject("published_at", LocalDateTime.class)
    );

    private JsonNode readJson(String raw) {
        return raw == null || raw.isBlank() ? null : objectMapper.readTree(raw);
    }

    public void recordSnapshot(String targetKind, long targetId, String targetKey, int versionNo,
                               String title, JsonNode snapshot, Long publishedBy, LocalDateTime publishedAt) {
        if (snapshot == null || !snapshot.isObject()) {
            return;
        }
        List<Integer> latest = jdbc.query(
                "SELECT version_no FROM cms_revision WHERE target_kind = ? AND target_id = ? ORDER BY id DESC LIMIT 1",
                (rs, rowNum) -> rs.getInt("version_no"),
                targetKind, targetId);
        if (!latest.isEmpty() && latest.get(0) == versionNo) {
            return;
        }

        String safeTitle = title == null ? "" : title.trim();
        if (safeTitle.length() > 120) {
            safeTitle = safeTitle.substring(0, 120);
        }
        LocalDateTime ts = publishedAt != null ? publishedAt : UtcTime.now();

        jdbc.update("""
                        INSERT INTO cms_revision
                            (target_kind, target_id, target_key, version_no, title, snapshot_json, published_by, published_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                targetKind, targetId, targetKey, versionNo, safeTitle,
                objectMapper.writeValueAsString(snapshot), publishedBy, ts);

        jdbc.update("""
                        DELETE FROM cms_revision
                         WHERE target_kind = ? AND target_id = ?
                           AND id NOT IN (
                               SELECT id FROM (
                                   SELECT id FROM cms_revision
                                    WHERE target_kind = ? AND target_id = ?
                                    ORDER BY id DESC LIMIT 4
                               ) t
                           )
                        """,
                targetKind, targetId, targetKind, targetId);
    }

    public List<RevisionRow> findPreviousThree(String targetKind, long targetId, Integer currentPublishedVersion) {
        List<RevisionRow> rows = jdbc.query("""
                        SELECT r.*, COALESCE(u.display_name, u.username) AS published_by_name
                          FROM cms_revision r
                          LEFT JOIN sys_user u ON u.id = r.published_by
                         WHERE r.target_kind = ? AND r.target_id = ?
                         ORDER BY r.id DESC
                         LIMIT 4
                        """,
                mapper, targetKind, targetId);
        List<RevisionRow> filtered = new ArrayList<>(rows);
        if (!filtered.isEmpty() && currentPublishedVersion != null
                && filtered.get(0).versionNo() == currentPublishedVersion) {
            filtered.remove(0);
        }
        return filtered.size() > 3 ? filtered.subList(0, 3) : filtered;
    }

    public Optional<RevisionRow> findById(long id) {
        List<RevisionRow> rows = jdbc.query("""
                        SELECT r.*, COALESCE(u.display_name, u.username) AS published_by_name
                          FROM cms_revision r
                          LEFT JOIN sys_user u ON u.id = r.published_by
                         WHERE r.id = ?
                        """,
                mapper, id);
        return rows.stream().findFirst();
    }

    public int deleteByTarget(String targetKind, long targetId) {
        return jdbc.update(
                "DELETE FROM cms_revision WHERE target_kind = ? AND target_id = ?",
                targetKind, targetId);
    }

    public Map<Long, Integer> countPreviousByKind(String targetKind, Map<Long, Integer> currentVersions) {
        if (currentVersions == null || currentVersions.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = new ArrayList<>(currentVersions.keySet());
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        List<Object> args = new ArrayList<>(ids.size() + 1);
        args.add(targetKind);
        args.addAll(ids);

        Map<Long, List<Integer>> byTarget = new LinkedHashMap<>();
        jdbc.query(
                "SELECT target_id, version_no FROM cms_revision WHERE target_kind = ? AND target_id IN ("
                        + placeholders + ") ORDER BY target_id ASC, id DESC",
                rs -> {
                    long tid = rs.getLong("target_id");
                    int vno = rs.getInt("version_no");
                    byTarget.computeIfAbsent(tid, k -> new ArrayList<>()).add(vno);
                },
                args.toArray()
        );

        Map<Long, Integer> result = new HashMap<>();
        for (Map.Entry<Long, Integer> entry : currentVersions.entrySet()) {
            long tid = entry.getKey();
            Integer curVer = entry.getValue();
            List<Integer> versions = byTarget.getOrDefault(tid, List.of());
            int count = versions.size();
            if (count > 0 && curVer != null && versions.get(0).equals(curVer)) {
                count -= 1;
            }
            result.put(tid, Math.min(3, Math.max(0, count)));
        }
        return result;
    }
}
