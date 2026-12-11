package com.company.cms.revision;

import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;

public record RevisionRow(
        long id,
        String targetKind,
        long targetId,
        String targetKey,
        int versionNo,
        String title,
        JsonNode snapshot,
        Long publishedBy,
        String publishedByName,
        LocalDateTime publishedAt
) {
}
