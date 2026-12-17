package com.company.cms.ai;

import com.company.cms.ai.config.AiProperties;
import com.company.cms.ai.service.AiProtocolClient;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiProtocolClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AiProperties properties = new AiProperties();
    private final AiProtocolClient client = new AiProtocolClient(properties, objectMapper);

    @Test
    void rendersOpenAiCompatBodyAndExtractsDeltaAndEmbedding() {
        AiProtocolClient.ProtocolConfig cfg = new AiProtocolClient.ProtocolConfig(
                "OPENAI_COMPAT", "OPENAI", "https://api.openai.com",
                "/v1/chat/completions", "/v1/embeddings", "gpt-4o-mini", "text-embedding-3-small",
                "{}", "", "choices[0].delta.content", "data[0].embedding",
                "sk-test", 30, 0.3
        );
        String body = client.buildChatBody(cfg, List.of(
                new AiProtocolClient.ChatMessage("system", "你是鑫链 AI 顾问"),
                new AiProtocolClient.ChatMessage("user", "介绍物流系统")
        ), true);

        JsonNode parsed = objectMapper.readTree(body);
        assertEquals("gpt-4o-mini", parsed.get("model").asString());
        assertTrue(parsed.get("stream").asBoolean());
        assertEquals(2, parsed.get("messages").size());

        JsonNode sseChunk = objectMapper.readTree("{\"choices\":[{\"delta\":{\"content\":\"你好\"}}]}");
        assertEquals("你好", client.extractText(sseChunk, "choices[0].delta.content"));

        JsonNode embResp = objectMapper.readTree("{\"data\":[{\"embedding\":[0.1,0.2,0.3]}]}");
        JsonNode embArr = client.extractNode(embResp, "data[0].embedding");
        assertEquals(3, embArr.size());
    }

    @Test
    void rendersCustomProtocolTemplateAndExtractsCustomJsonPath() {
        String template = "{\"modelName\":\"{{model}}\",\"sys\":\"{{systemPrompt}}\",\"q\":\"{{userMessage}}\",\"messages\":{{messages}},\"stream\":{{stream}}}";
        AiProtocolClient.ProtocolConfig cfg = new AiProtocolClient.ProtocolConfig(
                "CUSTOM", "CUSTOM", "https://gateway.example.com",
                "/api/chat", "/api/embed", "custom-llm", "",
                "{}", template, "output.chunks[0].text", "result.vec",
                "key-123", 30, 0.2
        );
        String body = client.renderCustomTemplate(cfg, List.of(
                new AiProtocolClient.ChatMessage("system", "只答“知识库”"),
                new AiProtocolClient.ChatMessage("user", "你好\n世界")
        ), false);

        JsonNode parsed = objectMapper.readTree(body);
        assertEquals("custom-llm", parsed.get("modelName").asString());
        assertEquals("只答“知识库”", parsed.get("sys").asString());
        assertEquals("你好\n世界", parsed.get("q").asString());
        assertFalse(parsed.get("stream").asBoolean());
        assertEquals(2, parsed.get("messages").size());

        JsonNode customResp = objectMapper.readTree("{\"output\":{\"chunks\":[{\"text\":\"来自自定义网关\"}]}}");
        assertEquals("来自自定义网关", client.extractText(customResp, "output.chunks[0].text"));
    }

    @Test
    void buildsOpenAiResponsesBodyWhenEndpointIsResponses() {
        AiProtocolClient.ProtocolConfig cfg = new AiProtocolClient.ProtocolConfig(
                "OPENAI_COMPAT", "OPENAI", "https://api.hcnsec.cn/v1",
                "/v1/responses", "/v1/embeddings", "glm-5.3-flash", "",
                "{}", "", "choices[0].delta.content", "data[0].embedding",
                "sk-test", 30, 0.3, false, "DEFAULT"
        );
        String body = client.buildChatBody(cfg, List.of(
                new AiProtocolClient.ChatMessage("system", "你是鑫链 AI 顾问"),
                new AiProtocolClient.ChatMessage("user", "介绍供应链系统")
        ), true);

        JsonNode parsed = objectMapper.readTree(body);
        assertEquals("glm-5.3-flash", parsed.get("model").asString());
        assertEquals("你是鑫链 AI 顾问", parsed.get("instructions").asString());
        assertEquals(1, parsed.get("input").size());
        assertEquals("介绍供应链系统", parsed.get("input").get(0).get("content").asString());
        assertTrue(AiProtocolClient.isResponsesEndpoint("https://api.hcnsec.cn/v1/responses"));
    }

    @Test
    void blankApiKeyDegradesGracefullyWithoutThrowing() {
        AiProtocolClient.ProtocolConfig cfg = client.resolveConfig(objectMapper.createObjectNode());
        AiProtocolClient.TestResult result = client.testConnection(cfg);
        assertFalse(result.ok());
        assertTrue(result.message().contains("AI_OPENAI_API_KEY"));
    }
}
