package com.company.cms.ai.repository;

import com.company.cms.common.UtcTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class AiKbDocumentRepository {

    private final JdbcTemplate jdbc;

    public AiKbDocumentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private final RowMapper<AiKbDocumentRow> mapper = (rs, rowNum) -> new AiKbDocumentRow(
            rs.getLong("id"),
            rs.getString("title"),
            rs.getString("doc_type"),
            rs.getString("category_tag"),
            rs.getString("source_key"),
            rs.getString("source_content_type"),
            rs.getString("source_content_id"),
            rs.getString("raw_content"),
            rs.getInt("enabled") == 1,
            rs.getInt("chunk_count"),
            rs.getString("sync_status"),
            rs.getString("last_error"),
            rs.getInt("lock_version"),
            rs.getObject("created_at", LocalDateTime.class),
            rs.getObject("updated_at", LocalDateTime.class),
            rs.getInt("deleted") == 1
    );

    public Optional<AiKbDocumentRow> findById(long id) {
        List<AiKbDocumentRow> rows = jdbc.query(
                "SELECT * FROM ai_kb_document WHERE id = ? AND deleted = 0", mapper, id);
        return rows.stream().findFirst();
    }

    public Optional<AiKbDocumentRow> findBySourceKeyIncludingDeleted(String sourceKey) {
        List<AiKbDocumentRow> rows = jdbc.query(
                "SELECT * FROM ai_kb_document WHERE source_key = ?", mapper, sourceKey);
        return rows.stream().findFirst();
    }

    public List<AiKbDocumentRow> findAllActiveCmsSync() {
        return jdbc.query(
                "SELECT * FROM ai_kb_document WHERE doc_type = 'CMS_SYNC' AND deleted = 0",
                mapper);
    }

    public List<AiKbDocumentRow> findPage(String docType, String categoryTag, Boolean enabled, String keyword,
                                          int offset, int limit) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(docType, categoryTag, enabled, keyword, args);
        args.add(limit);
        args.add(offset);
        return jdbc.query(
                "SELECT * FROM ai_kb_document" + where + " ORDER BY updated_at DESC, id DESC LIMIT ? OFFSET ?",
                mapper, args.toArray());
    }

    public long count(String docType, String categoryTag, Boolean enabled, String keyword) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(docType, categoryTag, enabled, keyword, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM ai_kb_document" + where, Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    private String buildWhere(String docType, String categoryTag, Boolean enabled, String keyword, List<Object> args) {
        StringBuilder where = new StringBuilder(" WHERE deleted = 0");
        if (docType != null && !docType.isBlank()) {
            where.append(" AND doc_type = ?");
            args.add(docType.trim());
        }
        if (categoryTag != null && !categoryTag.isBlank()) {
            where.append(" AND category_tag = ?");
            args.add(categoryTag.trim());
        }
        if (enabled != null) {
            where.append(" AND enabled = ?");
            args.add(enabled ? 1 : 0);
        }
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim()
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            where.append(" AND (title LIKE ? OR raw_content LIKE ?)");
            args.add(pattern);
            args.add(pattern);
        }
        return where.toString();
    }

    public long insert(String title, String docType, String categoryTag,
                       String sourceKey, String sourceContentType, String sourceContentId,
                       String rawContent, boolean enabled, Long actorId) {
        String sql = """
                INSERT INTO ai_kb_document
                    (title, doc_type, category_tag, source_key, source_content_type, source_content_id,
                     raw_content, enabled, chunk_count, sync_status, lock_version,
                     created_by, updated_by, created_at, updated_at, deleted)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, 'PENDING', 0, ?, ?, ?, ?, 0)
                """;
        LocalDateTime now = UtcTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, title);
            ps.setString(2, docType);
            ps.setString(3, categoryTag);
            ps.setString(4, sourceKey);
            ps.setString(5, sourceContentType);
            ps.setString(6, sourceContentId);
            ps.setString(7, rawContent);
            ps.setInt(8, enabled ? 1 : 0);
            ps.setObject(9, actorId);
            ps.setObject(10, actorId);
            ps.setObject(11, now);
            ps.setObject(12, now);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("创建知识库文档未返回主键");
        }
        return key.longValue();
    }

    public int update(long id, String title, String categoryTag, String rawContent, boolean enabled,
                      int expectedLockVersion, Long actorId) {
        return jdbc.update("""
                        UPDATE ai_kb_document
                           SET title = ?,
                               category_tag = ?,
                               raw_content = ?,
                               enabled = ?,
                               sync_status = 'PENDING',
                               last_error = NULL,
                               lock_version = lock_version + 1,
                               updated_by = ?,
                               updated_at = ?
                         WHERE id = ? AND lock_version = ? AND deleted = 0
                        """,
                title, categoryTag, rawContent, enabled ? 1 : 0, actorId, UtcTime.now(), id, expectedLockVersion);
    }

    public int reactivateCmsSync(long id, String title, String categoryTag, String rawContent, Long actorId) {
        return jdbc.update("""
                        UPDATE ai_kb_document
                           SET title = ?,
                               doc_type = 'CMS_SYNC',
                               category_tag = ?,
                               raw_content = ?,
                               enabled = 1,
                               deleted = 0,
                               sync_status = 'PENDING',
                               last_error = NULL,
                               lock_version = lock_version + 1,
                               updated_by = ?,
                               updated_at = ?
                         WHERE id = ?
                        """,
                title, categoryTag, rawContent, actorId, UtcTime.now(), id);
    }

    public void updateSyncState(long id, int chunkCount, String status, String lastError) {
        jdbc.update("""
                        UPDATE ai_kb_document
                           SET chunk_count = ?,
                               sync_status = ?,
                               last_error = ?,
                               updated_at = ?
                         WHERE id = ?
                        """,
                chunkCount, status, lastError, UtcTime.now(), id);
    }

    public int softDelete(long id, Long actorId) {
        return jdbc.update("""
                        UPDATE ai_kb_document
                           SET deleted = 1,
                               enabled = 0,
                               lock_version = lock_version + 1,
                               updated_by = ?,
                               updated_at = ?
                         WHERE id = ? AND deleted = 0
                        """,
                actorId, UtcTime.now(), id);
    }

    public void disableAndSoftDeleteById(long id, Long actorId) {
        softDelete(id, actorId);
    }
}
