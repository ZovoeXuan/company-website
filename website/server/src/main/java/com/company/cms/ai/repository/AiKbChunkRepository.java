package com.company.cms.ai.repository;

import com.company.cms.common.UtcTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Repository
public class AiKbChunkRepository {

    public record SearchCandidate(
            long chunkId,
            long documentId,
            String documentTitle,
            String docType,
            String categoryTag,
            String sourceContentType,
            String sourceContentId,
            int chunkIndex,
            String heading,
            String content,
            String embeddingJson,
            double fulltextScore
    ) {
    }

    private final JdbcTemplate jdbc;

    public AiKbChunkRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private final RowMapper<AiKbChunkRow> mapper = (rs, rowNum) -> new AiKbChunkRow(
            rs.getLong("id"),
            rs.getLong("document_id"),
            rs.getInt("chunk_index"),
            rs.getString("heading"),
            rs.getString("content"),
            rs.getInt("char_count"),
            rs.getString("embedding_model"),
            rs.getString("embedding_json"),
            rs.getObject("created_at", LocalDateTime.class),
            rs.getObject("updated_at", LocalDateTime.class)
    );

    private final RowMapper<SearchCandidate> candidateMapper = (rs, rowNum) -> new SearchCandidate(
            rs.getLong("chunk_id"),
            rs.getLong("document_id"),
            rs.getString("document_title"),
            rs.getString("doc_type"),
            rs.getString("category_tag"),
            rs.getString("source_content_type"),
            rs.getString("source_content_id"),
            rs.getInt("chunk_index"),
            rs.getString("heading"),
            rs.getString("content"),
            rs.getString("embedding_json"),
            rs.getDouble("ft_score")
    );

    public void deleteByDocumentId(long documentId) {
        jdbc.update("DELETE FROM ai_kb_chunk WHERE document_id = ?", documentId);
    }

    public void insertBatch(long documentId, List<ChunkDraft> chunks) {
        LocalDateTime now = UtcTime.now();
        String sql = """
                INSERT INTO ai_kb_chunk
                    (document_id, chunk_index, heading, content, char_count,
                     embedding_model, embedding_json, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        jdbc.batchUpdate(sql, chunks, 50, (ps, c) -> {
            ps.setLong(1, documentId);
            ps.setInt(2, c.chunkIndex());
            ps.setString(3, c.heading());
            ps.setString(4, c.content());
            ps.setInt(5, c.content().length());
            ps.setString(6, c.embeddingModel());
            ps.setString(7, c.embeddingJson());
            ps.setObject(8, now);
            ps.setObject(9, now);
        });
    }

    public List<AiKbChunkRow> findByDocumentId(long documentId) {
        return jdbc.query(
                "SELECT * FROM ai_kb_chunk WHERE document_id = ? ORDER BY chunk_index ASC",
                mapper, documentId);
    }

    public List<SearchCandidate> findAllActiveCandidates(int limit) {
        return jdbc.query("""
                        SELECT c.id AS chunk_id,
                               c.document_id,
                               d.title AS document_title,
                               d.doc_type,
                               d.category_tag,
                               d.source_content_type,
                               d.source_content_id,
                               c.chunk_index,
                               c.heading,
                               c.content,
                               c.embedding_json,
                               0.0 AS ft_score
                          FROM ai_kb_chunk c
                          JOIN ai_kb_document d ON d.id = c.document_id
                         WHERE d.enabled = 1 AND d.deleted = 0
                         ORDER BY d.updated_at DESC, c.chunk_index ASC
                         LIMIT ?
                        """,
                candidateMapper, limit);
    }

    public List<SearchCandidate> searchFulltext(String query, int limit) {
        return jdbc.query("""
                        SELECT c.id AS chunk_id,
                               c.document_id,
                               d.title AS document_title,
                               d.doc_type,
                               d.category_tag,
                               d.source_content_type,
                               d.source_content_id,
                               c.chunk_index,
                               c.heading,
                               c.content,
                               c.embedding_json,
                               MATCH(c.content) AGAINST (? IN NATURAL LANGUAGE MODE) AS ft_score
                          FROM ai_kb_chunk c
                          JOIN ai_kb_document d ON d.id = c.document_id
                         WHERE d.enabled = 1 AND d.deleted = 0
                           AND MATCH(c.content) AGAINST (? IN NATURAL LANGUAGE MODE) > 0
                         ORDER BY ft_score DESC
                         LIMIT ?
                        """,
                candidateMapper, query, query, limit);
    }

    public record ChunkDocSummary(long chunkId, long documentId, String documentTitle) {
    }

    public Map<Long, ChunkDocSummary> findDocSummariesByChunkIds(Collection<Long> chunkIds) {
        if (chunkIds == null || chunkIds.isEmpty()) {
            return Map.of();
        }
        List<Long> uniqueIds = chunkIds.stream().distinct().limit(500).toList();
        String placeholders = uniqueIds.stream().map(id -> "?").collect(Collectors.joining(","));
        String sql = """
                SELECT c.id AS chunk_id, d.id AS document_id, d.title AS document_title
                  FROM ai_kb_chunk c
                  JOIN ai_kb_document d ON d.id = c.document_id
                 WHERE c.id IN (%s)
                """.formatted(placeholders);
        Map<Long, ChunkDocSummary> map = new LinkedHashMap<>();
        jdbc.query(sql, rs -> {
            long cid = rs.getLong("chunk_id");
            map.put(cid, new ChunkDocSummary(cid, rs.getLong("document_id"), rs.getString("document_title")));
        }, uniqueIds.toArray());
        return map;
    }

    public record ChunkDraft(
            int chunkIndex,
            String heading,
            String content,
            String embeddingModel,
            String embeddingJson
    ) {
    }
}
