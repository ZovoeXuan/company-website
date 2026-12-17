package com.company.cms.ai.repository;

import com.company.cms.common.UtcTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class AiAgentConfigRepository {

    public static final String DEFAULT_KEY = "DEFAULT";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AiAgentConfigRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    private final RowMapper<AiAgentConfigRow> mapper = (rs, rowNum) -> new AiAgentConfigRow(
            rs.getLong("id"),
            rs.getString("config_key"),
            readJson(rs.getString("draft_json")),
            readJson(rs.getString("published_json")),
            rs.getString("publication_status"),
            rs.getInt("draft_version"),
            intOrNull(rs, "published_version"),
            rs.getInt("lock_version"),
            rs.getObject("published_at", LocalDateTime.class),
            rs.getObject("updated_at", LocalDateTime.class)
    );

    private static Integer intOrNull(java.sql.ResultSet rs, String col) throws java.sql.SQLException {
        Object val = rs.getObject(col);
        return val == null ? null : ((Number) val).intValue();
    }

    private JsonNode readJson(String raw) {
        return raw == null || raw.isBlank() ? null : objectMapper.readTree(raw);
    }

    public Optional<AiAgentConfigRow> findDefault() {
        List<AiAgentConfigRow> rows = jdbc.query(
                "SELECT * FROM ai_agent_config WHERE config_key = ? AND deleted = 0",
                mapper, DEFAULT_KEY);
        return rows.stream().findFirst();
    }

    public int updateDraft(JsonNode draft, int expectedLockVersion, Long actorId) {
        return jdbc.update("""
                        UPDATE ai_agent_config
                           SET draft_json = ?,
                               draft_version = draft_version + 1,
                               lock_version = lock_version + 1,
                               updated_at = ?,
                               updated_by = ?
                         WHERE config_key = ? AND lock_version = ? AND deleted = 0
                        """,
                objectMapper.writeValueAsString(draft), UtcTime.now(), actorId,
                DEFAULT_KEY, expectedLockVersion);
    }

    public int publish(JsonNode normalized, int expectedLockVersion, int expectedDraftVersion, Long actorId) {
        LocalDateTime now = UtcTime.now();
        return jdbc.update("""
                        UPDATE ai_agent_config
                           SET published_json = ?,
                               publication_status = 'PUBLISHED',
                               published_version = draft_version,
                               published_at = ?,
                               published_by = ?,
                               lock_version = lock_version + 1,
                               updated_at = ?,
                               updated_by = ?
                         WHERE config_key = ? AND lock_version = ? AND draft_version = ? AND deleted = 0
                        """,
                objectMapper.writeValueAsString(normalized), now, actorId, now, actorId,
                DEFAULT_KEY, expectedLockVersion, expectedDraftVersion);
    }
}
