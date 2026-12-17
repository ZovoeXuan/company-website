package com.company.cms.ai.dto;

public record AiFeedbackRequest(
        Long logId,
        String sessionId,
        String feedback
) {
}
