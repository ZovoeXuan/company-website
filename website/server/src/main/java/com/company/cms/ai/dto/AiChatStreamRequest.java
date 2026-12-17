package com.company.cms.ai.dto;

import java.util.List;

public record AiChatStreamRequest(
        String sessionId,
        String message,
        List<HistoryTurn> history
) {
    public record HistoryTurn(String role, String content) {
    }
}
