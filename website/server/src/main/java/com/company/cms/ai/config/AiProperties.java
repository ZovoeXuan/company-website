package com.company.cms.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * V2.0 AI 与知识库运行参数。API Key 仅通过服务端环境变量注入，严禁写入数据库或返回前端。
 */
@Component
@ConfigurationProperties(prefix = "cms.ai")
public class AiProperties {

    private boolean enabled = true;
    private OpenAiProps openai = new OpenAiProps();
    private RagProps rag = new RagProps();
    private RateLimitProps rateLimit = new RateLimitProps();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public OpenAiProps getOpenai() {
        return openai;
    }

    public void setOpenai(OpenAiProps openai) {
        this.openai = openai;
    }

    public RagProps getRag() {
        return rag;
    }

    public void setRag(RagProps rag) {
        this.rag = rag;
    }

    public RateLimitProps getRateLimit() {
        return rateLimit;
    }

    public void setRateLimit(RateLimitProps rateLimit) {
        this.rateLimit = rateLimit;
    }

    public static class OpenAiProps {
        private String baseUrl = "https://api.openai.com";
        private String apiKey = "";
        private String chatModel = "gpt-4o-mini";
        private String embeddingModel = "";
        private int timeoutSeconds = 45;
        private double temperature = 0.3;

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getChatModel() {
            return chatModel;
        }

        public void setChatModel(String chatModel) {
            this.chatModel = chatModel;
        }

        public String getEmbeddingModel() {
            return embeddingModel;
        }

        public void setEmbeddingModel(String embeddingModel) {
            this.embeddingModel = embeddingModel;
        }

        public int getTimeoutSeconds() {
            return timeoutSeconds;
        }

        public void setTimeoutSeconds(int timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
        }

        public double getTemperature() {
            return temperature;
        }

        public void setTemperature(double temperature) {
            this.temperature = temperature;
        }
    }

    public static class RagProps {
        private int chunkSize = 420;
        private int chunkOverlap = 60;
        private int topK = 5;
        private double minScore = 0.25;

        public int getChunkSize() {
            return chunkSize;
        }

        public void setChunkSize(int chunkSize) {
            this.chunkSize = chunkSize;
        }

        public int getChunkOverlap() {
            return chunkOverlap;
        }

        public void setChunkOverlap(int chunkOverlap) {
            this.chunkOverlap = chunkOverlap;
        }

        public int getTopK() {
            return topK;
        }

        public void setTopK(int topK) {
            this.topK = topK;
        }

        public double getMinScore() {
            return minScore;
        }

        public void setMinScore(double minScore) {
            this.minScore = minScore;
        }
    }

    public static class RateLimitProps {
        private int ipPerMinute = 15;
        private int maxQueryLength = 500;
        private int maxHistoryTurns = 6;

        public int getIpPerMinute() {
            return ipPerMinute;
        }

        public void setIpPerMinute(int ipPerMinute) {
            this.ipPerMinute = ipPerMinute;
        }

        public int getMaxQueryLength() {
            return maxQueryLength;
        }

        public void setMaxQueryLength(int maxQueryLength) {
            this.maxQueryLength = maxQueryLength;
        }

        public int getMaxHistoryTurns() {
            return maxHistoryTurns;
        }

        public void setMaxHistoryTurns(int maxHistoryTurns) {
            this.maxHistoryTurns = maxHistoryTurns;
        }
    }
}
