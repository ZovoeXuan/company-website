package com.company.cms.ai.repository;

import com.company.cms.common.UtcTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class AiModelProviderRepository {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RowMapper<AiModelProviderRow> mapper;

    public AiModelProviderRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.mapper = (rs, rowNum) -> {
            String advRaw = rs.getString("advanced_json");
            JsonNode adv = (advRaw == null || advRaw.isBlank()) ? null : this.objectMapper.readTree(advRaw);
            int latencyVal = rs.getInt("last_test_latency_ms");
            Integer latency = rs.wasNull() ? null : latencyVal;
            return new AiModelProviderRow(
                    rs.getLong("id"),
                    rs.getString("name"),
                    rs.getString("remark"),
                    rs.getString("protocol_type"),
                    rs.getString("base_url"),
                    rs.getInt("use_full_url") == 1,
                    rs.getString("api_key_encrypted"),
                    rs.getString("api_key_masked"),
                    rs.getString("default_model"),
                    rs.getString("embedding_model"),
                    adv,
                    rs.getInt("is_active") == 1,
                    rs.getString("last_test_status"),
                    latency,
                    rs.getInt("lock_version"),
                    rs.getObject("created_at", LocalDateTime.class),
                    rs.getObject("updated_at", LocalDateTime.class)
            );
        };
    }

    public List<AiModelProviderRow> findAll() {
        return jdbc.query(
                "SELECT * FROM ai_model_provider WHERE deleted = 0 ORDER BY is_active DESC, updated_at DESC, id DESC",
                mapper);
    }

    public Optional<AiModelProviderRow> findById(long id) {
        List<AiModelProviderRow> rows = jdbc.query(
                "SELECT * FROM ai_model_provider WHERE id = ? AND deleted = 0",
                mapper, id);
        return rows.stream().findFirst();
    }

    public Optional<AiModelProviderRow> findCurrentActive() {
        List<AiModelProviderRow> rows = jdbc.query(
                "SELECT * FROM ai_model_provider WHERE deleted = 0 AND is_active = 1 ORDER BY updated_at DESC LIMIT 1",
                mapper);
        return rows.stream().findFirst();
    }

    public long countAll() {
        Long cnt = jdbc.queryForObject("SELECT COUNT(*) FROM ai_model_provider WHERE deleted = 0", Long.class);
        return cnt == null ? 0 : cnt;
    }

    public long insert(String name, String remark, String protocolType, String baseUrl, boolean useFullUrl,
                       String apiKeyEncrypted, String apiKeyMasked, String defaultModel, String embeddingModel,
                       JsonNode advancedJson, boolean isActive, Long actorId) {
        String sql = """
                INSERT INTO ai_model_provider
                    (name, remark, protocol_type, base_url, use_full_url,
                     api_key_encrypted, api_key_masked, default_model, embedding_model,
                     advanced_json, is_active, lock_version, created_by, updated_by, created_at, updated_at, deleted)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, 0)
                """;
        LocalDateTime now = UtcTime.now();
        String advStr = advancedJson == null ? null : objectMapper.writeValueAsString(advancedJson);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name);
            if (remark == null) ps.setNull(2, Types.VARCHAR); else ps.setString(2, remark);
            ps.setString(3, protocolType);
            ps.setString(4, baseUrl);
            ps.setInt(5, useFullUrl ? 1 : 0);
            if (apiKeyEncrypted == null) ps.setNull(6, Types.LONGVARCHAR); else ps.setString(6, apiKeyEncrypted);
            if (apiKeyMasked == null) ps.setNull(7, Types.VARCHAR); else ps.setString(7, apiKeyMasked);
            ps.setString(8, defaultModel);
            if (embeddingModel == null) ps.setNull(9, Types.VARCHAR); else ps.setString(9, embeddingModel);
            if (advStr == null) ps.setNull(10, Types.LONGVARCHAR); else ps.setString(10, advStr);
            ps.setInt(11, isActive ? 1 : 0);
            if (actorId == null) ps.setNull(12, Types.BIGINT); else ps.setLong(12, actorId);
            if (actorId == null) ps.setNull(13, Types.BIGINT); else ps.setLong(13, actorId);
            ps.setObject(14, now);
            ps.setObject(15, now);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("新建模型配置未返回主键");
        }
        return key.longValue();
    }

    public int update(long id, String name, String remark, String protocolType, String baseUrl, boolean useFullUrl,
                      String apiKeyEncrypted, String apiKeyMasked, String defaultModel, String embeddingModel,
                      JsonNode advancedJson, int expectedLockVersion, Long actorId) {
        String sql = """
                UPDATE ai_model_provider
                   SET name = ?,
                       remark = ?,
                       protocol_type = ?,
                       base_url = ?,
                       use_full_url = ?,
                       api_key_encrypted = ?,
                       api_key_masked = ?,
                       default_model = ?,
                       embedding_model = ?,
                       advanced_json = ?,
                       lock_version = lock_version + 1,
                       updated_by = ?,
                       updated_at = ?
                 WHERE id = ? AND deleted = 0 AND lock_version = ?
                """;
        String advStr = advancedJson == null ? null : objectMapper.writeValueAsString(advancedJson);
        return jdbc.update(sql, name, remark, protocolType, baseUrl, useFullUrl ? 1 : 0,
                apiKeyEncrypted, apiKeyMasked, defaultModel, embeddingModel, advStr,
                actorId, UtcTime.now(), id, expectedLockVersion);
    }

    public void deactivateAll(Long actorId) {
        jdbc.update(
                "UPDATE ai_model_provider SET is_active = 0, updated_by = ?, updated_at = ? WHERE deleted = 0 AND is_active = 1",
                actorId, UtcTime.now());
    }

    public int activateById(long id, Long actorId) {
        return jdbc.update(
                "UPDATE ai_model_provider SET is_active = 1, updated_by = ?, updated_at = ? WHERE id = ? AND deleted = 0",
                actorId, UtcTime.now(), id);
    }

    public void updateTestResult(long id, String status, int latencyMs) {
        jdbc.update(
                "UPDATE ai_model_provider SET last_test_status = ?, last_test_latency_ms = ?, updated_at = ? WHERE id = ? AND deleted = 0",
                status, Math.max(0, latencyMs), UtcTime.now(), id);
    }

    public int softDelete(long id, Long actorId) {
        return jdbc.update(
                "UPDATE ai_model_provider SET deleted = 1, is_active = 0, updated_by = ?, updated_at = ? WHERE id = ? AND deleted = 0",
                actorId, UtcTime.now(), id);
    }
}
