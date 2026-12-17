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
public class AiChatLogRepository {

    private final JdbcTemplate jdbc;

    public AiChatLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private final RowMapper<AiChatLogRow> mapper = (rs, rowNum) -> {
        long faqIdVal = rs.getLong("converted_faq_doc_id");
        Long faqId = rs.wasNull() ? null : faqIdVal;
        return new AiChatLogRow(
                rs.getLong("id"),
                rs.getString("session_id"),
                rs.getString("user_query"),
                rs.getString("assistant_reply"),
                rs.getString("hit_status"),
                rs.getString("matched_chunk_ids_json"),
                rs.getString("recommended_cards_json"),
                rs.getInt("latency_ms"),
                rs.getString("feedback"),
                faqId,
                rs.getString("client_ip_hash"),
                rs.getObject("created_at", LocalDateTime.class)
        );
    };

    public long insert(String sessionId, String userQuery, String assistantReply, String hitStatus,
                       String matchedChunkIdsJson, String recommendedCardsJson,
                       int latencyMs, String clientIpHash) {
        String sql = """
                INSERT INTO ai_chat_log
                    (session_id, user_query, assistant_reply, hit_status,
                     matched_chunk_ids_json, recommended_cards_json, latency_ms,
                     client_ip_hash, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        LocalDateTime now = UtcTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, sessionId);
            ps.setString(2, userQuery);
            ps.setString(3, assistantReply);
            ps.setString(4, hitStatus);
            ps.setString(5, matchedChunkIdsJson);
            ps.setString(6, recommendedCardsJson);
            ps.setInt(7, Math.max(0, latencyMs));
            ps.setString(8, clientIpHash);
            ps.setObject(9, now);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("写入对话日志未返回主键");
        }
        return key.longValue();
    }

    public Optional<AiChatLogRow> findById(long id) {
        List<AiChatLogRow> rows = jdbc.query("SELECT * FROM ai_chat_log WHERE id = ?", mapper, id);
        return rows.stream().findFirst();
    }

    public int updateFeedback(long id, String sessionId, String feedback) {
        return jdbc.update(
                "UPDATE ai_chat_log SET feedback = ? WHERE id = ? AND session_id = ?",
                feedback, id, sessionId);
    }

    public void updateConvertedFaqDocId(long id, long faqDocId) {
        jdbc.update("UPDATE ai_chat_log SET converted_faq_doc_id = ? WHERE id = ?", faqDocId, id);
    }

    public List<AiChatLogRow> findPage(String hitStatus, String feedback, String keyword,
                                       LocalDateTime from, LocalDateTime to,
                                       int offset, int limit) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(hitStatus, feedback, keyword, from, to, args);
        args.add(limit);
        args.add(offset);
        return jdbc.query(
                "SELECT * FROM ai_chat_log" + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                mapper, args.toArray());
    }

    public long count(String hitStatus, String feedback, String keyword,
                      LocalDateTime from, LocalDateTime to) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(hitStatus, feedback, keyword, from, to, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_log" + where, Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    private String buildWhere(String hitStatus, String feedback, String keyword,
                              LocalDateTime from, LocalDateTime to, List<Object> args) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        if (hitStatus != null && !hitStatus.isBlank()) {
            String st = hitStatus.trim().toUpperCase();
            if ("MISS".equals(st) || "NEEDS_ATTENTION".equals(st)) {
                where.append(" AND hit_status IN ('LOW_CONFIDENCE', 'OUT_OF_SCOPE', 'ERROR')");
            } else {
                where.append(" AND hit_status = ?");
                args.add(st);
            }
        }
        if (feedback != null && !feedback.isBlank()) {
            where.append(" AND feedback = ?");
            args.add(feedback.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim()
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            where.append(" AND (user_query LIKE ? OR assistant_reply LIKE ?)");
            args.add(pattern);
            args.add(pattern);
        }
        if (from != null) {
            where.append(" AND created_at >= ?");
            args.add(from);
        }
        if (to != null) {
            where.append(" AND created_at <= ?");
            args.add(to);
        }
        return where.toString();
    }
}
