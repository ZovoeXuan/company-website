package com.company.cms.ai.service;

import com.company.cms.ai.config.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 纯 Java 21 HttpClient 大模型网关：
 * - 默认支持 OpenAI 兼容协议（OpenAI / 豆包 / DeepSeek / 通义千问 / Ollama）
 * - 支持自定义 JSON 请求模板与 JSONPath 增量提取
 * - API Key 仅从服务端环境变量注入，绝不落库或回显
 */
@Component
public class AiProtocolClient {

    private static final Logger log = LoggerFactory.getLogger(AiProtocolClient.class);
    private static final Pattern PATH_TOKEN = Pattern.compile("([^.\\[\\]]+)|\\[(\\d+)]");

    public record ChatMessage(String role, String content) {
    }

    public record ProtocolConfig(
            String protocolMode,
            String presetProvider,
            String baseUrl,
            String chatPath,
            String embeddingPath,
            String chatModel,
            String embeddingModel,
            String customHeadersJson,
            String customRequestTemplate,
            String customDeltaJsonPath,
            String customEmbeddingJsonPath,
            String apiKey,
            int timeoutSeconds,
            double temperature,
            boolean useFullUrl,
            String thinkingMode
    ) {
        public ProtocolConfig(
                String protocolMode,
                String presetProvider,
                String baseUrl,
                String chatPath,
                String embeddingPath,
                String chatModel,
                String embeddingModel,
                String customHeadersJson,
                String customRequestTemplate,
                String customDeltaJsonPath,
                String customEmbeddingJsonPath,
                String apiKey,
                int timeoutSeconds,
                double temperature
        ) {
            this(protocolMode, presetProvider, baseUrl, chatPath, embeddingPath,
                    chatModel, embeddingModel, customHeadersJson, customRequestTemplate,
                    customDeltaJsonPath, customEmbeddingJsonPath, apiKey, timeoutSeconds,
                    temperature, false, "DEFAULT");
        }

        public boolean hasApiKey() {
            return apiKey != null && !apiKey.isBlank();
        }

        public boolean isReadyForChat() {
            if (baseUrl == null || baseUrl.isBlank() || chatModel == null || chatModel.isBlank()) {
                return false;
            }
            if (hasApiKey()) {
                return true;
            }
            // Local gateways (e.g. Ollama / vLLM on loopback) may work without an API key
            String lower = baseUrl.toLowerCase();
            return lower.contains("://127.0.0.1") || lower.contains("://localhost");
        }
    }

    public record TestResult(boolean ok, String mode, String model, String baseUrl, String message, long latencyMs) {
    }

    public record ModelsResult(List<String> models, String endpointUrl) {
    }

    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public AiProtocolClient(AiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public ProtocolConfig resolveConfig(JsonNode cfgNode) {
        AiProperties.OpenAiProps env = properties.getOpenai();
        String protocolMode = nonBlank(text(cfgNode, "protocolMode"), "OPENAI_COMPAT");
        String presetProvider = nonBlank(text(cfgNode, "presetProvider"), "OPENAI");
        String baseUrl = nonBlank(text(cfgNode, "customBaseUrl"), env.getBaseUrl());
        String chatPath = nonBlank(text(cfgNode, "customChatPath"), "/v1/chat/completions");
        String embeddingPath = nonBlank(text(cfgNode, "customEmbeddingPath"), "/v1/embeddings");
        String chatModel = nonBlank(text(cfgNode, "customChatModel"), env.getChatModel());
        String embeddingModel = nonBlank(text(cfgNode, "customEmbeddingModel"), env.getEmbeddingModel());
        String customHeadersJson = nonBlank(text(cfgNode, "customHeadersJson"), "{}");
        String customRequestTemplate = text(cfgNode, "customRequestTemplate");
        String customDeltaJsonPath = nonBlank(text(cfgNode, "customDeltaJsonPath"), "choices[0].delta.content");
        String customEmbeddingJsonPath = nonBlank(text(cfgNode, "customEmbeddingJsonPath"), "data[0].embedding");
        return new ProtocolConfig(
                protocolMode, presetProvider, baseUrl, chatPath, embeddingPath,
                chatModel, embeddingModel, customHeadersJson, customRequestTemplate,
                customDeltaJsonPath, customEmbeddingJsonPath,
                env.getApiKey() == null ? "" : env.getApiKey().trim(),
                Math.max(5, Math.min(120, env.getTimeoutSeconds())),
                env.getTemperature()
        );
    }

    public String streamChat(ProtocolConfig cfg, List<ChatMessage> messages, Consumer<String> onDelta) throws Exception {
        String url = cfg.useFullUrl() ? cfg.baseUrl().trim() : joinUrl(cfg.baseUrl(), cfg.chatPath());
        String body = buildChatBody(cfg, messages, true);

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(cfg.timeoutSeconds()))
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        applyAuthAndHeaders(reqBuilder, cfg);

        HttpResponse<InputStream> response = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String errText;
            try (InputStream is = response.body()) {
                errText = new String(is.readNBytes(512), StandardCharsets.UTF_8);
            }
            throw new IllegalStateException(formatUpstreamHttpError(response.statusCode(), errText, url));
        }

        boolean isResponsesApi = isResponsesEndpoint(url);
        String contentType = response.headers().firstValue("Content-Type").orElse("").toLowerCase();
        StringBuilder full = new StringBuilder();

        if (!contentType.contains("text/event-stream")) {
            String raw;
            try (InputStream is = response.body()) {
                raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
            JsonNode root = objectMapper.readTree(raw);
            String delta = isResponsesApi
                    ? extractResponsesFullText(root)
                    : extractText(root, cfg.customDeltaJsonPath());
            if (delta.isEmpty()) {
                delta = extractText(root, "choices[0].message.content");
            }
            if (!delta.isEmpty()) {
                full.append(delta);
                onDelta.accept(delta);
            }
            return full.toString();
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue;
                }
                String payload = line.substring(5).trim();
                if (payload.isEmpty() || "[DONE]".equals(payload)) {
                    break;
                }
                try {
                    JsonNode chunk = objectMapper.readTree(payload);
                    String delta;
                    if (isResponsesApi) {
                        String type = text(chunk, "type");
                        delta = "response.output_text.delta".equals(type) ? text(chunk, "delta") : "";
                    } else {
                        delta = extractText(chunk, cfg.customDeltaJsonPath());
                        if (delta.isEmpty() && !"choices[0].delta.content".equals(cfg.customDeltaJsonPath())) {
                            delta = extractText(chunk, "choices[0].delta.content");
                        }
                    }
                    if (!delta.isEmpty()) {
                        full.append(delta);
                        onDelta.accept(delta);
                    }
                } catch (Exception parseEx) {
                    log.debug("Skip unparseable SSE chunk: {}", payload);
                }
            }
        }
        return full.toString();
    }

    public List<Double> embed(ProtocolConfig cfg, String text) {
        if (!cfg.hasApiKey() || cfg.embeddingModel() == null || cfg.embeddingModel().isBlank()) {
            return null;
        }
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            String url = joinUrl(cfg.baseUrl(), cfg.embeddingPath());
            ObjectNode payload = objectMapper.createObjectNode();
            payload.put("model", cfg.embeddingModel());
            payload.put("input", text);

            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(Math.min(cfg.timeoutSeconds(), 20)))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8));
            applyAuthAndHeaders(reqBuilder, cfg);

            HttpResponse<String> response = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Embedding request failed HTTP {}: {}", response.statusCode(),
                        response.body().length() > 200 ? response.body().substring(0, 200) : response.body());
                return null;
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode arr = extractNode(root, cfg.customEmbeddingJsonPath());
            if (arr == null || !arr.isArray()) {
                arr = extractNode(root, "data[0].embedding");
            }
            if (arr == null || !arr.isArray() || arr.isEmpty()) {
                return null;
            }
            List<Double> vector = new ArrayList<>(arr.size());
            for (JsonNode n : arr) {
                if (n != null && n.isNumber()) {
                    vector.add(n.asDouble());
                }
            }
            return vector.isEmpty() ? null : vector;
        } catch (Exception ex) {
            log.warn("Embedding generation skipped due to error: {}", ex.getMessage());
            return null;
        }
    }

    public TestResult testConnection(ProtocolConfig cfg) {
        long start = System.currentTimeMillis();
        if (!cfg.isReadyForChat()) {
            return new TestResult(false, cfg.protocolMode(), cfg.chatModel(), cfg.baseUrl(),
                    "未检测到可用的模型 API Key（或服务端环境变量 AI_OPENAI_API_KEY）；当前处于本地知识库兜底模式，应用可正常使用。",
                    System.currentTimeMillis() - start);
        }
        try {
            ProtocolConfig probeCfg = new ProtocolConfig(
                    cfg.protocolMode(), cfg.presetProvider(), cfg.baseUrl(), cfg.chatPath(), cfg.embeddingPath(),
                    cfg.chatModel(), cfg.embeddingModel(), cfg.customHeadersJson(), cfg.customRequestTemplate(),
                    cfg.customDeltaJsonPath(), cfg.customEmbeddingJsonPath(), cfg.apiKey(),
                    Math.min(cfg.timeoutSeconds(), 12), cfg.temperature(), cfg.useFullUrl(), cfg.thinkingMode()
            );
            String reply = streamChat(probeCfg, List.of(
                    new ChatMessage("user", "请仅回复：OK")
            ), delta -> {
            });
            long ms = System.currentTimeMillis() - start;
            String preview = reply == null ? "" : reply.trim();
            if (preview.length() > 40) preview = preview.substring(0, 40) + "…";
            return new TestResult(true, cfg.protocolMode(), cfg.chatModel(), cfg.baseUrl(),
                    "连接成功" + (preview.isEmpty() ? "" : "，模型返回：" + preview), ms);
        } catch (Exception ex) {
            long ms = System.currentTimeMillis() - start;
            return new TestResult(false, cfg.protocolMode(), cfg.chatModel(), cfg.baseUrl(),
                    "连接失败：" + ex.getMessage(), ms);
        }
    }

    public ModelsResult fetchModels(String baseUrl, boolean useFullUrl, String apiKey,
                                    String customHeadersJson, int timeoutSeconds) throws Exception {
        String url = resolveModelsUrl(baseUrl, useFullUrl);
        ProtocolConfig tmpCfg = new ProtocolConfig(
                "OPENAI_COMPAT", "OPENAI", baseUrl, "/v1/chat/completions", "/v1/embeddings",
                "", "", customHeadersJson == null ? "{}" : customHeadersJson, "",
                "choices[0].delta.content", "data[0].embedding",
                apiKey == null ? "" : apiKey.trim(),
                Math.max(3, Math.min(15, timeoutSeconds)), 0.3, useFullUrl, "DEFAULT"
        );
        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(Math.max(3, Math.min(15, timeoutSeconds))))
                .header("Accept", "application/json")
                .GET();
        applyAuthAndHeaders(reqBuilder, tmpCfg);

        HttpResponse<InputStream> response = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());
        String raw;
        try (InputStream is = response.body()) {
            raw = new String(is.readNBytes(1024 * 1024), StandardCharsets.UTF_8);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException(formatUpstreamHttpError(response.statusCode(), raw, url));
        }
        JsonNode root = objectMapper.readTree(raw);
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        JsonNode data = root.get("data");
        if (data == null || !data.isArray()) {
            data = root.get("models");
        }
        if (data != null && data.isArray()) {
            for (JsonNode item : data) {
                if (item == null) continue;
                String id = item.isString() ? item.asString().trim()
                        : nonBlank(text(item, "id"), text(item, "name"));
                if (!id.isBlank()) {
                    ids.add(id);
                }
            }
        }
        List<String> sorted = new ArrayList<>(ids);
        sorted.sort(String::compareToIgnoreCase);
        return new ModelsResult(sorted, url);
    }

    public static String resolveModelsUrl(String baseUrl, boolean useFullUrl) {
        String b = baseUrl == null ? "" : baseUrl.trim();
        while (b.endsWith("/")) {
            b = b.substring(0, b.length() - 1);
        }
        if (useFullUrl) {
            for (String suffix : List.of("/chat/completions", "/completions", "/responses")) {
                if (b.endsWith(suffix)) {
                    b = b.substring(0, b.length() - suffix.length());
                    break;
                }
            }
            if (b.endsWith("/models")) {
                return b;
            }
            return b + "/models";
        }
        if (b.endsWith("/models")) {
            return b;
        }
        if (b.matches(".*/v\\d+$")) {
            return b + "/models";
        }
        return b + "/v1/models";
    }

    public String buildChatBody(ProtocolConfig cfg, List<ChatMessage> messages, boolean stream) {
        if ("CUSTOM".equalsIgnoreCase(cfg.protocolMode())
                && cfg.customRequestTemplate() != null && !cfg.customRequestTemplate().isBlank()) {
            return renderCustomTemplate(cfg, messages, stream);
        }
        String effectiveUrl = cfg.useFullUrl() ? (cfg.baseUrl() == null ? "" : cfg.baseUrl().trim())
                : joinUrl(cfg.baseUrl(), cfg.chatPath());
        if (isResponsesEndpoint(effectiveUrl)) {
            return buildResponsesBody(cfg, messages, stream);
        }
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", cfg.chatModel());
        root.put("stream", stream);
        root.put("temperature", cfg.temperature());
        ArrayNode arr = objectMapper.createArrayNode();
        for (ChatMessage m : messages) {
            ObjectNode msg = objectMapper.createObjectNode();
            msg.put("role", m.role());
            msg.put("content", m.content());
            arr.add(msg);
        }
        root.set("messages", arr);
        if ("ENABLED".equalsIgnoreCase(cfg.thinkingMode())) {
            ObjectNode thinking = objectMapper.createObjectNode();
            thinking.put("type", "enabled");
            root.set("thinking", thinking);
        } else if ("DISABLED".equalsIgnoreCase(cfg.thinkingMode())) {
            ObjectNode thinking = objectMapper.createObjectNode();
            thinking.put("type", "disabled");
            root.set("thinking", thinking);
        }
        return objectMapper.writeValueAsString(root);
    }

    public String renderCustomTemplate(ProtocolConfig cfg, List<ChatMessage> messages, boolean stream) {
        ArrayNode messagesNode = objectMapper.createArrayNode();
        String systemPrompt = "";
        String userMessage = "";
        for (ChatMessage m : messages) {
            ObjectNode msg = objectMapper.createObjectNode();
            msg.put("role", m.role());
            msg.put("content", m.content());
            messagesNode.add(msg);
            if ("system".equals(m.role())) {
                systemPrompt = m.content();
            } else if ("user".equals(m.role())) {
                userMessage = m.content();
            }
        }
        String messagesJson = objectMapper.writeValueAsString(messagesNode);
        String escapedSystem = escapeJsonStringContent(systemPrompt);
        String escapedUser = escapeJsonStringContent(userMessage);
        String escapedModel = escapeJsonStringContent(cfg.chatModel());

        return cfg.customRequestTemplate()
                .replace("\"{{messages}}\"", messagesJson)
                .replace("{{messages}}", messagesJson)
                .replace("{{model}}", escapedModel)
                .replace("{{systemPrompt}}", escapedSystem)
                .replace("{{userMessage}}", escapedUser)
                .replace("{{temperature}}", String.valueOf(cfg.temperature()))
                .replace("{{stream}}", String.valueOf(stream));
    }

    public String extractText(JsonNode root, String path) {
        JsonNode node = extractNode(root, path);
        if (node == null || node.isNull()) {
            return "";
        }
        return node.isString() ? node.asString() : "";
    }

    public JsonNode extractNode(JsonNode root, String path) {
        if (root == null || path == null || path.isBlank()) {
            return null;
        }
        JsonNode current = root;
        Matcher matcher = PATH_TOKEN.matcher(path.trim());
        while (matcher.find() && current != null) {
            String prop = matcher.group(1);
            String idx = matcher.group(2);
            if (prop != null) {
                current = current.get(prop);
            } else if (idx != null) {
                int index = Integer.parseInt(idx);
                current = current.isArray() && index >= 0 && index < current.size()
                        ? current.get(index) : null;
            }
        }
        return current;
    }

    private void applyAuthAndHeaders(HttpRequest.Builder reqBuilder, ProtocolConfig cfg) {
        boolean authOverridden = false;
        if (cfg.customHeadersJson() != null && !cfg.customHeadersJson().isBlank()) {
            try {
                JsonNode headersNode = objectMapper.readTree(cfg.customHeadersJson());
                if (headersNode != null && headersNode.isObject()) {
                    for (Map.Entry<String, JsonNode> entry : headersNode.properties()) {
                        String key = entry.getKey() == null ? "" : entry.getKey().trim();
                        if (key.isEmpty() || entry.getValue() == null || !entry.getValue().isString()) continue;
                        String val = entry.getValue().asString().replace("{{apiKey}}", cfg.apiKey());
                        if ("authorization".equalsIgnoreCase(key)) {
                            authOverridden = true;
                        }
                        reqBuilder.header(key, val);
                    }
                }
            } catch (Exception ex) {
                log.warn("Ignoring invalid customHeadersJson: {}", ex.getMessage());
            }
        }
        if (!authOverridden && cfg.hasApiKey()) {
            reqBuilder.header("Authorization", "Bearer " + cfg.apiKey());
        }
    }

    private String escapeJsonStringContent(String raw) {
        String quoted = objectMapper.writeValueAsString(raw == null ? "" : raw);
        return quoted.length() >= 2 ? quoted.substring(1, quoted.length() - 1) : "";
    }

    static String joinUrl(String baseUrl, String path) {
        String b = baseUrl == null ? "" : baseUrl.trim();
        String p = path == null ? "" : path.trim();
        if (p.startsWith("http://") || p.startsWith("https://")) {
            return p;
        }
        if (b.endsWith("/")) {
            b = b.substring(0, b.length() - 1);
        }
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        // Avoid double version prefix when baseUrl already ends with /v1, /v2, /v3 etc.
        if (b.matches(".*/v\\d+$") && p.startsWith("/v1/")) {
            p = p.substring(3);
        }
        return b + p;
    }

    public static boolean isResponsesEndpoint(String url) {
        if (url == null || url.isBlank()) return false;
        String clean = url.trim().toLowerCase();
        int q = clean.indexOf('?');
        if (q >= 0) clean = clean.substring(0, q);
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        return clean.endsWith("/responses");
    }

    private String buildResponsesBody(ProtocolConfig cfg, List<ChatMessage> messages, boolean stream) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", cfg.chatModel());
        root.put("stream", stream);
        StringBuilder sysBuf = new StringBuilder();
        ArrayNode inputArr = objectMapper.createArrayNode();
        for (ChatMessage m : messages) {
            if ("system".equalsIgnoreCase(m.role())) {
                if (!sysBuf.isEmpty()) sysBuf.append("\n\n");
                sysBuf.append(m.content());
            } else {
                ObjectNode item = objectMapper.createObjectNode();
                item.put("role", m.role());
                item.put("content", m.content());
                inputArr.add(item);
            }
        }
        if (!sysBuf.isEmpty()) {
            root.put("instructions", sysBuf.toString());
        }
        root.set("input", inputArr);
        return objectMapper.writeValueAsString(root);
    }

    private String extractResponsesFullText(JsonNode root) {
        if (root == null) return "";
        String direct = extractText(root, "output_text");
        if (!direct.isEmpty()) return direct;
        String first = extractText(root, "output[0].content[0].text");
        if (!first.isEmpty()) return first;
        JsonNode output = root.get("output");
        if (output != null && output.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode item : output) {
                JsonNode content = item.get("content");
                if (content != null && content.isArray()) {
                    for (JsonNode part : content) {
                        String t = text(part, "text");
                        if (!t.isEmpty()) sb.append(t);
                    }
                }
            }
            return sb.toString();
        }
        return "";
    }

    private static String formatUpstreamHttpError(int status, String rawBody, String url) {
        String snippet = rawBody == null ? "" : rawBody.trim();
        if (snippet.length() > 240) snippet = snippet.substring(0, 240) + "…";
        if (status == 401) {
            return "API Key 鉴权失败（HTTP 401 Invalid token）：请核对 Key 是否复制错字符（注意 1/l/I 区分），或检查该令牌在中转站是否已过期/禁用。原始返回：" + snippet;
        }
        if (status == 403) {
            return "无权访问该模型或接口（HTTP 403）：请检查 API Key 权限分组或余额。原始返回：" + snippet;
        }
        if (status == 404) {
            return "接口地址不存在（HTTP 404，" + url + "）：请检查 Base URL，或确认是否需切换为 Responses API (/v1/responses) / 完整 URL。原始返回：" + snippet;
        }
        if (status == 429) {
            return "请求过于频繁或额度不足（HTTP 429）：请稍后重试或检查账户额度。原始返回：" + snippet;
        }
        return "模型接口返回 HTTP " + status + "：" + snippet;
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) return "";
        JsonNode val = node.get(field);
        return val == null || val.isNull() ? "" : val.asString().trim();
    }

    private static String nonBlank(String first, String fallback) {
        return first != null && !first.isBlank() ? first : (fallback == null ? "" : fallback);
    }
}
