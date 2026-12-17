package com.company.cms.ai.service;

import com.company.cms.ai.config.AiProperties;
import com.company.cms.ai.dto.AiDocumentRequest;
import com.company.cms.ai.repository.AiKbChunkRepository;
import com.company.cms.ai.repository.AiKbChunkRow;
import com.company.cms.ai.repository.AiKbDocumentRepository;
import com.company.cms.ai.repository.AiKbDocumentRow;
import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiException;
import com.company.cms.common.ErrorCode;
import com.company.cms.common.PageQuery;
import com.company.cms.common.PageResult;
import com.company.cms.system.AuditLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class KbDocumentService {

    private static final long MAX_IMPORT_BYTES = 2L * 1024L * 1024L;
    private static final Set<String> ALLOWED_DOC_TYPES = Set.of("MANUAL", "FAQ", "CMS_SYNC");
    private static final Set<String> ALLOWED_IMPORT_EXT = Set.of(".md", ".txt");

    private final AiKbDocumentRepository documents;
    private final AiKbChunkRepository chunks;
    private final KbChunker chunker;
    private final AiProperties properties;
    private final AiAgentConfigService configService;
    private final AiModelProviderService providerService;
    private final AiProtocolClient protocolClient;
    private final AuditLogService audit;
    private final ObjectMapper objectMapper;

    public KbDocumentService(AiKbDocumentRepository documents,
                             AiKbChunkRepository chunks,
                             KbChunker chunker,
                             AiProperties properties,
                             AiAgentConfigService configService,
                             AiModelProviderService providerService,
                             AiProtocolClient protocolClient,
                             AuditLogService audit,
                             ObjectMapper objectMapper) {
        this.documents = documents;
        this.chunks = chunks;
        this.chunker = chunker;
        this.properties = properties;
        this.configService = configService;
        this.providerService = providerService;
        this.protocolClient = protocolClient;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    public PageResult<Map<String, Object>> list(String docType, String categoryTag, Boolean enabled,
                                                String keyword, PageQuery query) {
        List<AiKbDocumentRow> rows = documents.findPage(docType, categoryTag, enabled, keyword,
                query.offset(), query.pageSize());
        long total = documents.count(docType, categoryTag, enabled, keyword);
        List<Map<String, Object>> items = rows.stream().map(this::toSummaryView).toList();
        return PageResult.of(items, query.page(), query.pageSize(), total);
    }

    public Map<String, Object> detail(long id) {
        AiKbDocumentRow row = documents.findById(id)
                .orElseThrow(() -> ApiException.notFound("知识库文档不存在"));
        return toDetailView(row);
    }

    public List<Map<String, Object>> listChunks(long documentId) {
        documents.findById(documentId)
                .orElseThrow(() -> ApiException.notFound("知识库文档不存在"));
        return chunks.findByDocumentId(documentId).stream().map(this::toChunkView).toList();
    }

    @Transactional
    public Map<String, Object> create(AiDocumentRequest req, CmsPrincipal actor) {
        String title = required(req.title(), 160, "title", "文档标题");
        String rawContent = required(req.rawContent(), 200_000, "rawContent", "文档内容");
        String docType = normalizeDocType(req.docType(), "MANUAL");
        if ("CMS_SYNC".equals(docType)) {
            throw ApiException.validation("docType", "CMS_SYNC 文档请通过「同步已发布 CMS 内容」生成");
        }
        String categoryTag = nonBlank(req.categoryTag(), "产品能力", 60);
        boolean enabled = req.enabled() == null || req.enabled();

        long id = documents.insert(title, docType, categoryTag, null, null, null, rawContent, enabled, actor.id());
        rebuildChunks(id, rawContent);
        audit.success(actor.id(), "AI_KB_CREATE", "AI_KB_DOC", id, "新建知识文档：" + title);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> update(long id, AiDocumentRequest req, CmsPrincipal actor) {
        AiKbDocumentRow existing = documents.findById(id)
                .orElseThrow(() -> ApiException.notFound("知识库文档不存在"));
        String title = required(req.title(), 160, "title", "文档标题");
        String rawContent = required(req.rawContent(), 200_000, "rawContent", "文档内容");
        String categoryTag = nonBlank(req.categoryTag(), existing.categoryTag(), 60);
        boolean enabled = req.enabled() == null ? existing.enabled() : req.enabled();
        int expectedLock = req.expectedLockVersion() == null ? existing.lockVersion() : req.expectedLockVersion();

        int updated = documents.update(id, title, categoryTag, rawContent, enabled, expectedLock, actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "文档已被他人修改，请刷新后重试");
        }
        rebuildChunks(id, rawContent);
        audit.success(actor.id(), "AI_KB_UPDATE", "AI_KB_DOC", id, "更新知识文档：" + title);
        return detail(id);
    }

    @Transactional
    public void delete(long id, CmsPrincipal actor) {
        AiKbDocumentRow existing = documents.findById(id)
                .orElseThrow(() -> ApiException.notFound("知识库文档不存在"));
        documents.softDelete(id, actor.id());
        chunks.deleteByDocumentId(id);
        audit.success(actor.id(), "AI_KB_DELETE", "AI_KB_DOC", id, "删除知识文档：" + existing.title());
    }

    @Transactional
    public Map<String, Object> importFile(MultipartFile file, String categoryTag, CmsPrincipal actor) {
        if (file == null || file.isEmpty()) {
            throw ApiException.validation("file", "请选择要导入的 .md 或 .txt 文件");
        }
        if (file.getSize() > MAX_IMPORT_BYTES) {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE, "文件大小不能超过 2MB");
        }
        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().trim();
        String lower = originalName.toLowerCase(Locale.ROOT);
        String matchedExt = ALLOWED_IMPORT_EXT.stream().filter(lower::endsWith).findFirst().orElse(null);
        if (matchedExt == null) {
            throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA, "仅支持导入 .md 或 .txt 文本文件");
        }
        String content;
        try {
            byte[] bytes = file.getBytes();
            content = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString()
                    .trim();
        } catch (CharacterCodingException ex) {
            throw ApiException.validation("file", "文件必须是有效的 UTF-8 文本编码");
        } catch (Exception ex) {
            throw ApiException.validation("file", "读取文件失败：" + ex.getMessage());
        }
        if (content.isEmpty()) {
            throw ApiException.validation("file", "文件内容不能为空");
        }

        String title = originalName.substring(0, originalName.length() - matchedExt.length()).trim();
        if (title.isEmpty()) {
            title = "导入文档";
        }
        if (title.length() > 160) {
            title = title.substring(0, 160);
        }
        String tag = nonBlank(categoryTag, "产品能力", 60);
        long id = documents.insert(title, "MANUAL", tag, null, null, null, content, true, actor.id());
        rebuildChunks(id, content);
        audit.success(actor.id(), "AI_KB_IMPORT", "AI_KB_DOC", id, "导入知识文档：" + originalName);
        return detail(id);
    }

    public int rebuildChunks(long documentId, String rawContent) {
        try {
            List<KbChunker.TextChunk> textChunks = chunker.chunk(
                    rawContent, properties.getRag().getChunkSize(), properties.getRag().getChunkOverlap());
            AiProtocolClient.ProtocolConfig cfg = providerService.resolveEffectiveConfig(configService.effectivePublishedJson());
            boolean canEmbed = cfg.isReadyForChat() && cfg.embeddingModel() != null && !cfg.embeddingModel().isBlank();

            List<AiKbChunkRepository.ChunkDraft> drafts = new ArrayList<>(textChunks.size());
            for (KbChunker.TextChunk tc : textChunks) {
                String embJson = null;
                String embModel = null;
                if (canEmbed) {
                    List<Double> vec = protocolClient.embed(cfg, tc.content());
                    if (vec != null && !vec.isEmpty()) {
                        embJson = objectMapper.writeValueAsString(vec);
                        embModel = cfg.embeddingModel();
                    }
                }
                drafts.add(new AiKbChunkRepository.ChunkDraft(
                        tc.index(), tc.heading(), tc.content(), embModel, embJson));
            }
            chunks.deleteByDocumentId(documentId);
            if (!drafts.isEmpty()) {
                chunks.insertBatch(documentId, drafts);
            }
            documents.updateSyncState(documentId, drafts.size(), "READY", null);
            return drafts.size();
        } catch (Exception ex) {
            String err = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            if (err.length() > 480) err = err.substring(0, 480);
            documents.updateSyncState(documentId, 0, "FAILED", err);
            return 0;
        }
    }

    public Map<String, Object> createFaqDraft(String question, String answer, String categoryTag, Long actorId) {
        String title = required(question, 160, "title", "问题标题");
        String body = answer == null || answer.isBlank()
                ? "## " + title + "\n\n（请补充标准答案后保存启用）"
                : "## " + title + "\n\n" + answer.trim();
        String tag = nonBlank(categoryTag, "FAQ", 60);
        long id = documents.insert(title, "FAQ", tag, null, null, null, body, false, actorId);
        rebuildChunks(id, body);
        return detail(id);
    }

    private Map<String, Object> toSummaryView(AiKbDocumentRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", String.valueOf(row.id()));
        map.put("title", row.title());
        map.put("docType", row.docType());
        map.put("categoryTag", row.categoryTag());
        map.put("sourceContentType", row.sourceContentType());
        map.put("sourceContentId", row.sourceContentId());
        map.put("enabled", row.enabled());
        map.put("chunkCount", row.chunkCount());
        map.put("syncStatus", row.syncStatus());
        map.put("lastError", row.lastError());
        map.put("lockVersion", row.lockVersion());
        map.put("updatedAt", row.updatedAt() == null ? null : row.updatedAt().atOffset(ZoneOffset.UTC).toString());
        return map;
    }

    private Map<String, Object> toDetailView(AiKbDocumentRow row) {
        Map<String, Object> map = toSummaryView(row);
        map.put("rawContent", row.rawContent());
        map.put("createdAt", row.createdAt() == null ? null : row.createdAt().atOffset(ZoneOffset.UTC).toString());
        return map;
    }

    private Map<String, Object> toChunkView(AiKbChunkRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", String.valueOf(row.id()));
        map.put("documentId", String.valueOf(row.documentId()));
        map.put("chunkIndex", row.chunkIndex());
        map.put("heading", row.heading());
        map.put("content", row.content());
        map.put("charCount", row.charCount());
        map.put("embeddingModel", row.embeddingModel());
        map.put("hasEmbedding", row.embeddingJson() != null && !row.embeddingJson().isBlank());
        return map;
    }

    private static String normalizeDocType(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_DOC_TYPES.contains(upper)) {
            throw ApiException.validation("docType", "文档类型不合法");
        }
        return upper;
    }

    private static String required(String raw, int max, String field, String label) {
        String val = raw == null ? "" : raw.trim();
        if (val.isEmpty()) {
            throw ApiException.validation(field, label + "不能为空");
        }
        if (val.length() > max) {
            throw ApiException.validation(field, label + "不能超过 " + max + " 字符");
        }
        return val;
    }

    private static String nonBlank(String raw, String fallback, int max) {
        String val = (raw == null || raw.isBlank()) ? fallback : raw.trim();
        return val.length() <= max ? val : val.substring(0, max);
    }
}
