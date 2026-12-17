package com.company.cms.ai.dto;

import java.util.List;

public record AiPlaygroundRequest(
        String message,
        List<AiChatStreamRequest.HistoryTurn> history
) {
}
