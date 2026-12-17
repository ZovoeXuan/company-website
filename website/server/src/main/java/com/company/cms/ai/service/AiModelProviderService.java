package com.company.cms.ai.service;

import com.company.cms.ai.config.AiProperties;
import com.company.cms.ai.dto.AiProviderProbeRequest;
import com.company.cms.ai.dto.AiProviderRequest;
import com.company.cms.ai.repository.AiModelProviderRepository;
import com.company.cms.ai.repository.AiModelProviderRow;
import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiException;
import com.company.cms.common.ErrorCode;
import com.company.cms.lead.LeadCrypto;
import com.company.cms.system.AuditLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * CC Switch 风格多模型供应商配置管理与实时热切换核心：
 * - AES-256-GCM 加密存储 API Key（复用 LeadCrypto 同源密钥），对外仅返回脱敏值
 * - 事务化一键切换 active 供应商并即时刷新内存缓存，下一次对话/检索立即生效
 * - 无启用配置时平滑降级至环境变量 AI_OPENAI_*，最终兜底本地知识库检索
 */
@Service
public class AiModelProviderService {

    private static final Set<String> ALLOWED_PROTOCOLS = Set.of("OPENAI", "CUSTOM");
    private static final Set<String> ALLOWED_THINKING = Set.of("DEFAULT", "ENABLED", "DISABLED");

    private final AiModelProviderRepository repository;
    private final LeadCrypto crypto;
    private final AiProtocolClient protocolClient;
    private final AiProperties properties;
    private final AuditLogService audit;
    private final ObjectMapper objectMapper;

    private volatile Optional<AiModelProviderRow> activeCache;

    public AiModelProviderService(AiModelProviderRepository repository,
                                  LeadCrypto crypto,
                                  AiProtocolClient protocolClient,
                                  AiProperties properties,
                                  AuditLogService audit,
                                  ObjectMapper objectMapper) {
        this.repository = repository;
        this.crypto = crypto;
        this.protocolClient = protocolClient;
        this.properties = properties;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    public List<Map<String, Object>> listAll() {
        return repository.findAll().stream().map(this::toView).toList();
    }

    public Optional<AiModelProviderRow> getActiveProvider() {
        Optional<AiModelProviderRow> cached = this.activeCache;
        if (cached != null) {
            return cached;
        }
        Optional<AiModelProviderRow> loaded = repository.findCurrentActive();
        this.activeCache = loaded;
        return loaded;
    }

    public void invalidateCache() {
        this.activeCache = null;
    }

    /**
     * 解析当前生效的大模型连接配置：优先当前启用中的 DB 模型配置，其次环境变量兜底。
     */
    public AiProtocolClient.ProtocolConfig resolveEffectiveConfig(JsonNode agentCfgNode) {
        Optional<AiModelProviderRow> activeOpt = getActiveProvider();
        if (activeOpt.isPresent()) {
            return toProtocolConfig(activeOpt.get());
        }
        return protocolClient.resolveConfig(agentCfgNode);
    }

    @Transactional
    public Map<String, Object> create(AiProviderRequest req, CmsPrincipal actor) {
        if (req == null) {
            throw ApiException.validation("body", "请求参数不能为空");
        }
        String name = required(req.name(), 80, "name", "配置名称");
        String remark = optionalText(req.remark(), 200);
        String protocolType = normalizeProtocol(req.protocolType());
        String baseUrl = validateBaseUrl(req.baseUrl());
        boolean useFullUrl = Boolean.TRUE.equals(req.useFullUrl());
        String defaultModel = required(req.defaultModel(), 120, "defaultModel", "默认模型");
        String embeddingModel = optionalText(req.embeddingModel(), 120);
        ObjectNode advanced = normalizeAdvanced(req.advancedJson());

        String rawKey = req.apiKey() == null ? "" : req.apiKey().trim();
        String encrypted = rawKey.isEmpty() ? null : crypto.encryptSecret(rawKey);
        String masked = rawKey.isEmpty() ? null : maskApiKey(rawKey);

        boolean shouldActivate = Boolean.TRUE.equals(req.activateNow()) || repository.countAll() == 0;
        if (shouldActivate) {
            repository.deactivateAll(actor.id());
        }

        long id = repository.insert(name, remark, protocolType, baseUrl, useFullUrl,
                encrypted, masked, defaultModel, embeddingModel, advanced, shouldActivate, actor.id());
        invalidateCache();
        audit.success(actor.id(), "AI_PROVIDER_CREATE", "AI_MODEL_PROVIDER", id,
                "新建模型配置：" + name + "（协议：" + protocolType + "，模型：" + defaultModel + "）");
        return toView(repository.findById(id).orElseThrow());
    }

    @Transactional
    public Map<String, Object> update(long id, AiProviderRequest req, CmsPrincipal actor) {
        if (req == null) {
            throw ApiException.validation("body", "请求参数不能为空");
        }
        AiModelProviderRow existing = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("模型配置不存在"));

        String name = required(req.name(), 80, "name", "配置名称");
        String remark = optionalText(req.remark(), 200);
        String protocolType = normalizeProtocol(req.protocolType());
        String baseUrl = validateBaseUrl(req.baseUrl());
        boolean useFullUrl = Boolean.TRUE.equals(req.useFullUrl());
        String defaultModel = required(req.defaultModel(), 120, "defaultModel", "默认模型");
        String embeddingModel = optionalText(req.embeddingModel(), 120);
        ObjectNode advanced = normalizeAdvanced(req.advancedJson());

        String encrypted = existing.apiKeyEncrypted();
        String masked = existing.apiKeyMasked();
        if (Boolean.TRUE.equals(req.clearApiKey())) {
            encrypted = null;
            masked = null;
        } else if (req.apiKey() != null && !req.apiKey().isBlank()) {
            String trimmed = req.apiKey().trim();
            encrypted = crypto.encryptSecret(trimmed);
            masked = maskApiKey(trimmed);
        }

        int expectedLock = req.expectedLockVersion() == null ? existing.lockVersion() : req.expectedLockVersion();
        int updated = repository.update(id, name, remark, protocolType, baseUrl, useFullUrl,
                encrypted, masked, defaultModel, embeddingModel, advanced, expectedLock, actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "配置已被他人修改，请刷新后重试");
        }
        if (Boolean.TRUE.equals(req.activateNow()) && !existing.isActive()) {
            repository.deactivateAll(actor.id());
            repository.activateById(id, actor.id());
        }
        invalidateCache();
        audit.success(actor.id(), "AI_PROVIDER_UPDATE", "AI_MODEL_PROVIDER", id,
                "更新模型配置：" + name + "（模型：" + defaultModel + "）");
        return toView(repository.findById(id).orElseThrow());
    }

    @Transactional
    public void delete(long id, CmsPrincipal actor) {
        AiModelProviderRow existing = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("模型配置不存在"));
        if (existing.isActive()) {
            throw new ApiException(ErrorCode.REFERENCED, "当前配置正在使用中，请先切换到其他模型配置后再删除");
        }
        repository.softDelete(id, actor.id());
        invalidateCache();
        audit.success(actor.id(), "AI_PROVIDER_DELETE", "AI_MODEL_PROVIDER", id,
                "删除模型配置：" + existing.name());
    }

    @Transactional
    public Map<String, Object> activate(long id, CmsPrincipal actor) {
        AiModelProviderRow target = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("模型配置不存在"));
        repository.deactivateAll(actor.id());
        repository.activateById(id, actor.id());
        invalidateCache();
        audit.success(actor.id(), "AI_PROVIDER_ACTIVATE", "AI_MODEL_PROVIDER", id,
                "热切换当前模型配置为：" + target.name() + "（" + target.defaultModel() + "）");
        return toView(repository.findById(id).orElseThrow());
    }

    public Map<String, Object> fetchModels(AiProviderProbeRequest req) {
        ProbeResolved resolved = resolveProbe(req, false);
        try {
            AiProtocolClient.ModelsResult result = protocolClient.fetchModels(
                    resolved.baseUrl(),
                    resolved.useFullUrl(),
                    resolved.apiKey(),
                    resolved.customHeadersJson(),
                    10
            );
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("models", result.models());
            out.put("endpointUrl", result.endpointUrl());
            out.put("count", result.models().size());
            return out;
        } catch (Exception ex) {
            throw ApiException.validation("baseUrl", ex.getMessage());
        }
    }

    public Map<String, Object> testSpeed(AiProviderProbeRequest req) {
        ProbeResolved resolved = resolveProbe(req, true);
        AiProtocolClient.ProtocolConfig cfg = new AiProtocolClient.ProtocolConfig(
                "CUSTOM".equalsIgnoreCase(resolved.protocolType()) ? "CUSTOM" : "OPENAI_COMPAT",
                "CUSTOM".equalsIgnoreCase(resolved.protocolType()) ? "CUSTOM" : "OPENAI",
                resolved.baseUrl(),
                resolved.chatPath(),
                resolved.embeddingPath(),
                resolved.defaultModel(),
                "",
                resolved.customHeadersJson(),
                resolved.customRequestTemplate(),
                resolved.deltaJsonPath(),
                resolved.embeddingJsonPath(),
                resolved.apiKey(),
                12,
                properties.getOpenai().getTemperature(),
                resolved.useFullUrl(),
                resolved.thinkingMode()
        );
        AiProtocolClient.TestResult res = protocolClient.testConnection(cfg);
        if (resolved.providerId() != null) {
            repository.updateTestResult(
                    resolved.providerId(),
                    res.ok() ? "SUCCESS" : "FAILED",
                    (int) Math.min(Integer.MAX_VALUE, res.latencyMs()));
            invalidateCache();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", res.ok());
        out.put("latencyMs", res.latencyMs());
        out.put("message", res.message());
        out.put("model", res.model());
        out.put("baseUrl", res.baseUrl());
        return out;
    }

    public AiProtocolClient.ProtocolConfig toProtocolConfig(AiModelProviderRow row) {
        JsonNode adv = row.advancedJson();
        String protocolMode = "CUSTOM".equalsIgnoreCase(row.protocolType()) ? "CUSTOM" : "OPENAI_COMPAT";
        String apiKey = row.apiKeyEncrypted() == null ? "" : crypto.decryptSecret(row.apiKeyEncrypted());
        AiProperties.OpenAiProps env = properties.getOpenai();

        return new AiProtocolClient.ProtocolConfig(
                protocolMode,
                "CUSTOM".equalsIgnoreCase(row.protocolType()) ? "CUSTOM" : "OPENAI",
                row.baseUrl(),
                nonBlank(text(adv, "chatPath"), "/v1/chat/completions"),
                nonBlank(text(adv, "embeddingPath"), "/v1/embeddings"),
                row.defaultModel(),
                row.embeddingModel() == null ? "" : row.embeddingModel(),
                nonBlank(text(adv, "customHeadersJson"), "{}"),
                text(adv, "customRequestTemplate"),
                nonBlank(text(adv, "deltaJsonPath"), "choices[0].delta.content"),
                nonBlank(text(adv, "embeddingJsonPath"), "data[0].embedding"),
                apiKey,
                Math.max(5, Math.min(120, env.getTimeoutSeconds())),
                env.getTemperature(),
                row.useFullUrl(),
                normalizeThinking(text(adv, "thinkingMode"))
        );
    }

    public static String maskApiKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() <= 6) {
            return "****";
        }
        String prefix = trimmed.startsWith("sk-") ? "sk-" : trimmed.substring(0, Math.min(3, trimmed.length()));
        String suffix = trimmed.substring(trimmed.length() - 4);
        return prefix + "****" + suffix;
    }

    public static String validateBaseUrl(String raw) {
        String url = raw == null ? "" : raw.trim();
        if (url.isEmpty()) {
            throw ApiException.validation("baseUrl", "API 请求地址不能为空");
        }
        if (url.length() > 500) {
            throw ApiException.validation("baseUrl", "API 请求地址不能超过 500 字符");
        }
        URI uri;
        try {
            uri = URI.create(url);
        } catch (Exception ex) {
            throw ApiException.validation("baseUrl", "API 请求地址格式不正确");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw ApiException.validation("baseUrl", "API 请求地址仅允许 http:// 或 https:// 协议");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw ApiException.validation("baseUrl", "API 请求地址缺少有效主机名");
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        if (lowerHost.startsWith("169.254.") || "0.0.0.0".equals(lowerHost)
                || lowerHost.startsWith("fe80:") || lowerHost.equals("metadata.google.internal")) {
            throw ApiException.validation("baseUrl", "不允许使用云元数据或链路本地地址");
        }
        return url;
    }

    private record ProbeResolved(
            Long providerId,
            String protocolType,
            String baseUrl,
            boolean useFullUrl,
            String apiKey,
            String defaultModel,
            String chatPath,
            String embeddingPath,
            String customHeadersJson,
            String customRequestTemplate,
            String deltaJsonPath,
            String embeddingJsonPath,
            String thinkingMode
    ) {
    }

    private ProbeResolved resolveProbe(AiProviderProbeRequest req, boolean requireModel) {
        if (req == null) {
            throw ApiException.validation("body", "缺少测试参数");
        }
        AiModelProviderRow existing = null;
        if (req.providerId() != null) {
            existing = repository.findById(req.providerId())
                    .orElseThrow(() -> ApiException.notFound("模型配置不存在"));
        }

        String protocolType = req.protocolType() != null && !req.protocolType().isBlank()
                ? normalizeProtocol(req.protocolType())
                : (existing != null ? existing.protocolType() : "OPENAI");
        String baseUrlRaw = req.baseUrl() != null && !req.baseUrl().isBlank()
                ? req.baseUrl()
                : (existing != null ? existing.baseUrl() : "");
        String baseUrl = validateBaseUrl(baseUrlRaw);
        boolean useFullUrl = req.useFullUrl() != null
                ? req.useFullUrl()
                : (existing != null && existing.useFullUrl());

        String apiKey;
        if (req.apiKey() != null && !req.apiKey().isBlank()) {
            apiKey = req.apiKey().trim();
        } else if (existing != null && existing.apiKeyEncrypted() != null) {
            apiKey = crypto.decryptSecret(existing.apiKeyEncrypted());
        } else {
            apiKey = "";
        }

        String defaultModel = req.defaultModel() != null && !req.defaultModel().isBlank()
                ? req.defaultModel().trim()
                : (existing != null ? existing.defaultModel() : "");
        if (requireModel && defaultModel.isBlank()) {
            throw ApiException.validation("defaultModel", "请先填写或选择默认模型名称");
        }

        JsonNode adv = req.advancedJson() != null && req.advancedJson().isObject()
                ? req.advancedJson()
                : (existing != null ? existing.advancedJson() : null);

        return new ProbeResolved(
                existing == null ? null : existing.id(),
                protocolType,
                baseUrl,
                useFullUrl,
                apiKey,
                defaultModel,
                nonBlank(text(adv, "chatPath"), "/v1/chat/completions"),
                nonBlank(text(adv, "embeddingPath"), "/v1/embeddings"),
                nonBlank(text(adv, "customHeadersJson"), "{}"),
                text(adv, "customRequestTemplate"),
                nonBlank(text(adv, "deltaJsonPath"), "choices[0].delta.content"),
                nonBlank(text(adv, "embeddingJsonPath"), "data[0].embedding"),
                normalizeThinking(text(adv, "thinkingMode"))
        );
    }

    private ObjectNode normalizeAdvanced(JsonNode raw) {
        ObjectNode out = objectMapper.createObjectNode();
        if (raw == null || !raw.isObject()) {
            out.put("wireApi", "CHAT_COMPLETIONS");
            out.put("chatPath", "/v1/chat/completions");
            out.put("embeddingPath", "/v1/embeddings");
            out.put("customHeadersJson", "{}");
            out.put("customRequestTemplate", "");
            out.put("deltaJsonPath", "choices[0].delta.content");
            out.put("embeddingJsonPath", "data[0].embedding");
            out.put("thinkingMode", "DEFAULT");
            return out;
        }
        String wireApi = normalizeWireApi(text(raw, "wireApi"));
        String defaultChatPath = "RESPONSES".equals(wireApi) ? "/v1/responses" : "/v1/chat/completions";
        out.put("wireApi", wireApi);
        out.put("chatPath", limit(nonBlank(text(raw, "chatPath"), defaultChatPath), 200));
        out.put("embeddingPath", limit(nonBlank(text(raw, "embeddingPath"), "/v1/embeddings"), 200));
        String headers = nonBlank(text(raw, "customHeadersJson"), "{}");
        try {
            JsonNode parsed = objectMapper.readTree(headers);
            if (!parsed.isObject()) {
                throw ApiException.validation("customHeadersJson", "自定义请求头必须是 JSON 对象");
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw ApiException.validation("customHeadersJson", "自定义请求头 JSON 格式不正确");
        }
        out.put("customHeadersJson", limit(headers, 2000));
        out.put("customRequestTemplate", limit(text(raw, "customRequestTemplate"), 8000));
        out.put("deltaJsonPath", limit(nonBlank(text(raw, "deltaJsonPath"), "choices[0].delta.content"), 120));
        out.put("embeddingJsonPath", limit(nonBlank(text(raw, "embeddingJsonPath"), "data[0].embedding"), 120));
        out.put("thinkingMode", normalizeThinking(text(raw, "thinkingMode")));
        return out;
    }

    private Map<String, Object> toView(AiModelProviderRow row) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(row.id()));
        m.put("name", row.name());
        m.put("remark", row.remark() == null ? "" : row.remark());
        m.put("protocolType", row.protocolType());
        m.put("baseUrl", row.baseUrl());
        m.put("useFullUrl", row.useFullUrl());
        m.put("apiKeyMasked", row.apiKeyMasked() == null ? "" : row.apiKeyMasked());
        m.put("hasApiKey", row.apiKeyEncrypted() != null && !row.apiKeyEncrypted().isBlank());
        m.put("defaultModel", row.defaultModel());
        m.put("embeddingModel", row.embeddingModel() == null ? "" : row.embeddingModel());
        m.put("advancedJson", row.advancedJson() != null ? row.advancedJson() : normalizeAdvanced(null));
        m.put("isActive", row.isActive());
        m.put("lastTestStatus", row.lastTestStatus());
        m.put("lastTestLatencyMs", row.lastTestLatencyMs());
        m.put("lockVersion", row.lockVersion());
        m.put("updatedAt", row.updatedAt() == null ? null : row.updatedAt().atOffset(ZoneOffset.UTC).toString());
        return m;
    }

    private static String normalizeProtocol(String raw) {
        String val = raw == null || raw.isBlank() ? "OPENAI" : raw.trim().toUpperCase(Locale.ROOT);
        if ("OPENAI_COMPAT".equals(val)) {
            return "OPENAI";
        }
        if (!ALLOWED_PROTOCOLS.contains(val)) {
            throw ApiException.validation("protocolType", "协议类型仅支持 OPENAI 或 CUSTOM");
        }
        return val;
    }

    private static String normalizeThinking(String raw) {
        if (raw == null || raw.isBlank()) return "DEFAULT";
        String up = raw.trim().toUpperCase(Locale.ROOT);
        return ALLOWED_THINKING.contains(up) ? up : "DEFAULT";
    }

    private static String normalizeWireApi(String raw) {
        if (raw == null || raw.isBlank()) return "CHAT_COMPLETIONS";
        String up = raw.trim().toUpperCase(Locale.ROOT);
        return "RESPONSES".equals(up) ? "RESPONSES" : "CHAT_COMPLETIONS";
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

    private static String optionalText(String raw, int max) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) return "";
        JsonNode val = node.get(field);
        return val == null || val.isNull() ? "" : val.asString().trim();
    }

    private static String nonBlank(String first, String fallback) {
        return first != null && !first.isBlank() ? first : fallback;
    }

    private static String limit(String raw, int max) {
        return raw.length() <= max ? raw : raw.substring(0, max);
    }
}
