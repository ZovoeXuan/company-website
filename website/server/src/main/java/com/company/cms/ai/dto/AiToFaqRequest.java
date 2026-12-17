package com.company.cms.ai.dto;

public record AiToFaqRequest(
        String title,
        String answer,
        String categoryTag
) {
}
