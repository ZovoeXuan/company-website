package com.company.cms.ai.service;

import com.company.cms.ai.config.AiProperties;
import com.company.cms.ai.repository.AiAgentConfigRepository;
import com.company.cms.ai.repository.AiAgentConfigRow;
import com.company.cms.ai.repository.AiKbDocumentRepository;
import com.company.cms.ai.repository.AiModelProviderRow;
import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiException;
import com.company.cms.common.ErrorCode;
import com.company.cms.system.AuditLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AiAgentConfigService {

    private static final int DEFAULT_CONTEXT_MEMORY_LIMIT = 300_000;
    private static final int MIN_CONTEXT_MEMORY_LIMIT = 16_000;
    private static final int MAX_CONTEXT_MEMORY_LIMIT = 2_000_000;
    public static final List<String> ALL_GLOBAL_SEARCH_SCOPES = List.of(
            "PRODUCT", "SERVICE_PAGE", "CASE", "NEWS", "ABOUT", "CONTACT"
    );
    private static final Set<String> ALLOWED_GLOBAL_SEARCH_SCOPES = Set.copyOf(ALL_GLOBAL_SEARCH_SCOPES);
    private static final Set<String> ALLOWED_MODES = Set.of("FULLSCREEN_AI", "HYBRID");
    private static final Set<String> ALLOWED_PROTOCOLS = Set.of("OPENAI_COMPAT", "CUSTOM");
    private static final Set<String> ALLOWED_PROVIDERS = Set.of("OPENAI", "DOUBAO", "DEEPSEEK", "QWEN", "OLLAMA", "CUSTOM");

    private final AiAgentConfigRepository repository;
    private final AiKbDocumentRepository kbDocumentRepository;
    private final AiModelProviderService providerService;
    private final AiProperties properties;
    private final AiProtocolClient protocolClient;
    private final AuditLogService audit;
    private final ObjectMapper objectMapper;

    public AiAgentConfigService(AiAgentConfigRepository repository,
                                AiKbDocumentRepository kbDocumentRepository,
                                AiModelProviderService providerService,
                                AiProperties properties,
                                AiProtocolClient protocolClient,
                                AuditLogService audit,
                                ObjectMapper objectMapper) {
        this.repository = repository;
        this.kbDocumentRepository = kbDocumentRepository;
        this.providerService = providerService;
        this.properties = properties;
        this.protocolClient = protocolClient;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    public JsonNode effectivePublishedJson() {
        return repository.findDefault()
                .filter(AiAgentConfigRow::isPublished)
                .map(AiAgentConfigRow::published)
                .orElseGet(objectMapper::createObjectNode);
    }

    public JsonNode effectiveDraftJson() {
        return repository.findDefault()
                .map(AiAgentConfigRow::draft)
                .orElseGet(objectMapper::createObjectNode);
    }

    public Map<String, Object> publicConfig() {
        AiAgentConfigRow row = repository.findDefault().orElse(null);
        JsonNode pub = (row != null && row.isPublished()) ? row.published() : objectMapper.createObjectNode();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", properties.isEnabled() && bool(pub, "enabled", true));
        data.put("defaultMode", text(pub, "defaultMode", "FULLSCREEN_AI"));
        data.put("theme", text(pub, "theme", "light"));
        data.put("agentName", text(pub, "agentName", "鑫链科技 AI 顾问"));
        data.put("welcomeTitle", text(pub, "welcomeTitle", "您好，我是鑫链科技 AI 顾问"));
        data.put("welcomeSubtitle", text(pub, "welcomeSubtitle", ""));
        data.put("voiceEnabled", bool(pub, "voiceEnabled", true));
        data.put("contextMemoryLimit", resolveContextMemoryLimit(pub));

        List<String> prompts = new java.util.ArrayList<>();
        JsonNode qp = pub.get("quickPrompts");
        if (qp != null && qp.isArray()) {
            for (JsonNode n : qp) {
                if (n != null && n.isString() && !n.asString().isBlank()) {
                    prompts.add(n.asString().trim());
                }
            }
        }
        data.put("quickPrompts", prompts);
        return data;
    }

    public Map<String, Object> adminView() {
        AiAgentConfigRow row = repository.findDefault()
                .orElseThrow(() -> ApiException.notFound("AI 智能体配置尚未初始化"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", String.valueOf(row.id()));
        data.put("configKey", row.configKey());
        ObjectNode draftNode = row.draft() != null && row.draft().isObject()
                ? (ObjectNode) row.draft().deepCopy()
                : objectMapper.createObjectNode();
        if (!draftNode.has("contextMemoryLimit") || !draftNode.get("contextMemoryLimit").canConvertToInt()) {
            draftNode.put("contextMemoryLimit", DEFAULT_CONTEXT_MEMORY_LIMIT);
        }
        if (!draftNode.has("globalSiteSearchEnabled") || !draftNode.get("globalSiteSearchEnabled").isBoolean()) {
            draftNode.put("globalSiteSearchEnabled", true);
        }
        if (!draftNode.has("globalSiteSearchScopes") || !draftNode.get("globalSiteSearchScopes").isArray()) {
            ArrayNode scopesArr = objectMapper.createArrayNode();
            ALL_GLOBAL_SEARCH_SCOPES.forEach(scopesArr::add);
            draftNode.set("globalSiteSearchScopes", scopesArr);
        }
        data.put("draft", draftNode);
        data.put("published", row.published());
        data.put("status", row.publicationStatus());
        data.put("draftVersion", row.draftVersion());
        data.put("publishedVersion", row.publishedVersion());
        data.put("lockVersion", row.lockVersion());
        data.put("hasUnpublishedChanges", row.hasUnpublishedChanges());
        data.put("publishedAt", row.publishedAt() == null ? null : row.publishedAt().atOffset(ZoneOffset.UTC).toString());
        data.put("envStatus", buildEnvStatus());
        return data;
    }

    @Transactional
    public Map<String, Object> saveDraft(JsonNode draft, int expectedLockVersion, CmsPrincipal actor) {
        ObjectNode normalized = normalize(draft);
        int updated = repository.updateDraft(normalized, expectedLockVersion, actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "配置已被他人修改，请刷新后重试");
        }
        audit.success(actor.id(), "AI_CONFIG_DRAFT", "AI_CONFIG", 1L, "保存 AI 智能体配置草稿");
        return adminView();
    }

    @Transactional
    public Map<String, Object> publish(int expectedLockVersion, int expectedDraftVersion, CmsPrincipal actor) {
        AiAgentConfigRow row = repository.findDefault()
                .orElseThrow(() -> ApiException.notFound("AI 智能体配置尚未初始化"));
        if (row.draftVersion() != expectedDraftVersion) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "草稿已变化，请刷新后重新发布");
        }
        ObjectNode normalized = normalize(row.draft());
        int updated = repository.publish(normalized, expectedLockVersion, expectedDraftVersion, actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "配置已被他人修改，请刷新后重试");
        }
        audit.success(actor.id(), "AI_CONFIG_PUBLISH", "AI_CONFIG", row.id(),
                row.draftVersion(), row.draftVersion(), "发布 AI 智能体配置 v" + row.draftVersion());
        return adminView();
    }

    public AiProtocolClient.TestResult testConnection() {
        JsonNode cfgNode = effectiveDraftJson();
        AiProtocolClient.ProtocolConfig cfg = providerService.resolveEffectiveConfig(cfgNode);
        return protocolClient.testConnection(cfg);
    }

    /**
     * 供顶部「3 步就绪引导条」使用的统一非敏感汇总接口（ADMIN / EDITOR 均可读取，不暴露任何密钥）。
     */
    public Map<String, Object> readinessView() {
        AiAgentConfigRow cfgRow = repository.findDefault().orElse(null);
        JsonNode pub = (cfgRow != null && cfgRow.isPublished() && cfgRow.published() != null)
                ? cfgRow.published() : objectMapper.createObjectNode();
        AiModelProviderRow activeProvider = providerService.getActiveProvider().orElse(null);
        AiProperties.OpenAiProps env = properties.getOpenai();
        boolean envReady = env.getApiKey() != null && !env.getApiKey().isBlank();

        boolean providerReady;
        String activeProviderName;
        String activeProviderModel;
        String activeProviderSource;
        String lastTestStatus = null;
        Integer lastTestLatencyMs = null;

        if (activeProvider != null) {
            AiProtocolClient.ProtocolConfig pCfg = providerService.toProtocolConfig(activeProvider);
            providerReady = pCfg.isReadyForChat() && !"FAILED".equalsIgnoreCase(activeProvider.lastTestStatus());
            activeProviderName = activeProvider.name();
            activeProviderModel = activeProvider.defaultModel();
            activeProviderSource = "PROVIDER";
            lastTestStatus = activeProvider.lastTestStatus();
            lastTestLatencyMs = activeProvider.lastTestLatencyMs();
        } else if (envReady) {
            providerReady = true;
            activeProviderName = "环境变量默认模型";
            activeProviderModel = env.getChatModel();
            activeProviderSource = "ENV";
        } else {
            providerReady = false;
            activeProviderName = "";
            activeProviderModel = "";
            activeProviderSource = "NONE";
        }

        long kbEnabledCount = kbDocumentRepository.count(null, null, true, null);
        long kbTotalCount = kbDocumentRepository.count(null, null, null, null);
        boolean sitePublished = cfgRow != null && cfgRow.isPublished();
        boolean siteEnabled = properties.isEnabled() && bool(pub, "enabled", true);
        String defaultMode = text(pub, "defaultMode", "FULLSCREEN_AI");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("providerReady", providerReady);
        out.put("activeProviderName", activeProviderName);
        out.put("activeProviderModel", activeProviderModel);
        out.put("activeProviderSource", activeProviderSource);
        out.put("lastTestStatus", lastTestStatus);
        out.put("lastTestLatencyMs", lastTestLatencyMs);
        out.put("kbEnabledCount", kbEnabledCount);
        out.put("kbTotalCount", kbTotalCount);
        out.put("siteEnabled", siteEnabled);
        out.put("sitePublished", sitePublished);
        out.put("defaultMode", defaultMode);
        out.put("hasUnpublishedChanges", cfgRow != null && cfgRow.hasUnpublishedChanges());
        return out;
    }

    private Map<String, Object> buildEnvStatus() {
        AiProperties.OpenAiProps env = properties.getOpenai();
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("enabled", properties.isEnabled());
        status.put("baseUrl", env.getBaseUrl());
        status.put("chatModel", env.getChatModel());
        status.put("embeddingModel", env.getEmbeddingModel());
        status.put("embeddingReady", env.getEmbeddingModel() != null && !env.getEmbeddingModel().isBlank());
        status.put("apiKeyConfigured", env.getApiKey() != null && !env.getApiKey().isBlank());
        status.put("timeoutSeconds", env.getTimeoutSeconds());
        status.put("temperature", env.getTemperature());
        return status;
    }

    private ObjectNode normalize(JsonNode raw) {
        if (raw == null || !raw.isObject()) {
            throw ApiException.validation("draft", "配置必须是 JSON 对象");
        }
        ObjectNode node = objectMapper.createObjectNode();
        node.put("enabled", bool(raw, "enabled", true));
        String mode = text(raw, "defaultMode", "FULLSCREEN_AI").toUpperCase();
        node.put("defaultMode", ALLOWED_MODES.contains(mode) ? mode : "FULLSCREEN_AI");
        node.put("theme", "dark".equalsIgnoreCase(text(raw, "theme", "light")) ? "dark" : "light");
        node.put("agentName", limit(text(raw, "agentName", "鑫链科技 AI 顾问"), 40));
        node.put("welcomeTitle", limit(text(raw, "welcomeTitle", "您好，我是鑫链科技 AI 顾问"), 80));
        node.put("welcomeSubtitle", limit(text(raw, "welcomeSubtitle", ""), 200));
        node.put("voiceEnabled", bool(raw, "voiceEnabled", true));

        ArrayNode quickPrompts = objectMapper.createArrayNode();
        JsonNode rawPrompts = raw.get("quickPrompts");
        if (rawPrompts != null && rawPrompts.isArray()) {
            for (int i = 0; i < Math.min(rawPrompts.size(), 6); i++) {
                JsonNode p = rawPrompts.get(i);
                if (p != null && p.isString()) {
                    String s = p.asString().trim();
                    if (!s.isEmpty()) {
                        quickPrompts.add(limit(s, 60));
                    }
                }
            }
        }
        node.set("quickPrompts", quickPrompts);
        node.put("personaPrompt", limit(text(raw, "personaPrompt", ""), 2000));
        node.put("fallbackMessage", limit(text(raw, "fallbackMessage", ""), 500));
        node.put("contextMemoryLimit", resolveContextMemoryLimit(raw));
        node.put("globalSiteSearchEnabled", bool(raw, "globalSiteSearchEnabled", true));
        ArrayNode scopesNode = objectMapper.createArrayNode();
        for (String scope : resolveGlobalSearchScopes(raw)) {
            scopesNode.add(scope);
        }
        node.set("globalSiteSearchScopes", scopesNode);

        JsonNode ragRaw = raw.get("rag");
        ObjectNode ragNode = objectMapper.createObjectNode();
        int topK = ragRaw != null && ragRaw.get("topK") != null && ragRaw.get("topK").isNumber()
                ? Math.max(1, Math.min(10, ragRaw.get("topK").asInt())) : properties.getRag().getTopK();
        double minScore = ragRaw != null && ragRaw.get("minScore") != null && ragRaw.get("minScore").isNumber()
                ? Math.max(0.05, Math.min(0.95, ragRaw.get("minScore").asDouble())) : properties.getRag().getMinScore();
        ragNode.put("topK", topK);
        ragNode.put("minScore", minScore);
        node.set("rag", ragNode);

        String protocolMode = text(raw, "protocolMode", "OPENAI_COMPAT").toUpperCase();
        node.put("protocolMode", ALLOWED_PROTOCOLS.contains(protocolMode) ? protocolMode : "OPENAI_COMPAT");
        String provider = text(raw, "presetProvider", "OPENAI").toUpperCase();
        node.put("presetProvider", ALLOWED_PROVIDERS.contains(provider) ? provider : "OPENAI");
        node.put("customBaseUrl", limit(text(raw, "customBaseUrl", ""), 300));
        node.put("customChatPath", limit(text(raw, "customChatPath", "/v1/chat/completions"), 200));
        node.put("customEmbeddingPath", limit(text(raw, "customEmbeddingPath", "/v1/embeddings"), 200));
        node.put("customChatModel", limit(text(raw, "customChatModel", ""), 120));
        node.put("customEmbeddingModel", limit(text(raw, "customEmbeddingModel", ""), 120));
        node.put("customHeadersJson", limit(text(raw, "customHeadersJson", "{}"), 2000));
        node.put("customRequestTemplate", limit(text(raw, "customRequestTemplate", ""), 8000));
        node.put("customDeltaJsonPath", limit(text(raw, "customDeltaJsonPath", "choices[0].delta.content"), 120));
        node.put("customEmbeddingJsonPath", limit(text(raw, "customEmbeddingJsonPath", "data[0].embedding"), 120));
        return node;
    }

    private static String text(JsonNode node, String field, String fallback) {
        if (node == null || !node.isObject()) return fallback;
        JsonNode val = node.get(field);
        return val == null || val.isNull() ? fallback : val.asString().trim();
    }

    private static boolean bool(JsonNode node, String field, boolean fallback) {
        if (node == null || !node.isObject()) return fallback;
        JsonNode val = node.get(field);
        return val == null || val.isNull() ? fallback : val.asBoolean(fallback);
    }

    public boolean isGlobalSiteSearchEnabled() {
        JsonNode pub = effectivePublishedJson();
        if (pub != null && pub.isObject() && pub.has("globalSiteSearchEnabled")) {
            return pub.get("globalSiteSearchEnabled").asBoolean(true);
        }
        return true;
    }

    public static boolean isGlobalSiteSearchEnabled(JsonNode node) {
        return bool(node, "globalSiteSearchEnabled", true);
    }

    public static Set<String> resolveGlobalSearchScopes(JsonNode node) {
        if (node == null || !node.isObject() || !node.has("globalSiteSearchScopes")
                || !node.get("globalSiteSearchScopes").isArray()) {
            return new java.util.LinkedHashSet<>(ALL_GLOBAL_SEARCH_SCOPES);
        }
        Set<String> out = new java.util.LinkedHashSet<>();
        for (JsonNode n : node.get("globalSiteSearchScopes")) {
            if (n != null && n.isString()) {
                String upper = n.asString().trim().toUpperCase();
                if (ALLOWED_GLOBAL_SEARCH_SCOPES.contains(upper)) {
                    out.add(upper);
                }
            }
        }
        return out;
    }

    public static int resolveContextMemoryLimit(JsonNode node) {
        if (node != null && node.isObject() && node.has("contextMemoryLimit")
                && node.get("contextMemoryLimit").canConvertToInt()) {
            int val = node.get("contextMemoryLimit").asInt();
            return Math.max(MIN_CONTEXT_MEMORY_LIMIT, Math.min(MAX_CONTEXT_MEMORY_LIMIT, val));
        }
        return DEFAULT_CONTEXT_MEMORY_LIMIT;
    }

    private static String limit(String raw, int max) {
        return raw.length() <= max ? raw : raw.substring(0, max);
    }
}
