package com.company.cms.ai.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 标题与段落感知的中文知识切片器。
 */
@Component
public class KbChunker {

    private static final Pattern HEADING_PATTERN = Pattern.compile("^#{1,6}\\s+(.+)$");

    public record TextChunk(int index, String heading, String content) {
    }

    public List<TextChunk> chunk(String rawText, int chunkSize, int overlap) {
        int safeSize = Math.max(120, chunkSize);
        int safeOverlap = Math.max(0, Math.min(overlap, safeSize / 2));
        if (rawText == null || rawText.isBlank()) {
            return List.of();
        }

        String normalized = rawText.replace("\r\n", "\n").replace('\r', '\n').trim();
        String[] lines = normalized.split("\n");

        List<Section> sections = new ArrayList<>();
        String currentHeading = "";
        StringBuilder currentBody = new StringBuilder();

        for (String line : lines) {
            String trimmed = line.trim();
            Matcher m = HEADING_PATTERN.matcher(trimmed);
            if (m.matches()) {
                if (!currentBody.isEmpty() && !currentBody.toString().isBlank()) {
                    sections.add(new Section(currentHeading, currentBody.toString().trim()));
                    currentBody.setLength(0);
                }
                currentHeading = m.group(1).trim();
                continue;
            }
            if (!trimmed.isEmpty()) {
                if (!currentBody.isEmpty()) {
                    currentBody.append('\n');
                }
                currentBody.append(trimmed);
            } else if (!currentBody.isEmpty() && currentBody.charAt(currentBody.length() - 1) != '\n') {
                currentBody.append('\n');
            }
        }
        if (!currentBody.isEmpty() && !currentBody.toString().isBlank()) {
            sections.add(new Section(currentHeading, currentBody.toString().trim()));
        }

        if (sections.isEmpty()) {
            sections.add(new Section(currentHeading, normalized));
        }

        List<TextChunk> result = new ArrayList<>();
        int index = 0;
        for (Section sec : sections) {
            String body = sec.body();
            if (body.length() <= safeSize) {
                String content = sec.heading().isBlank() ? body : sec.heading() + "\n" + body;
                result.add(new TextChunk(index++, sec.heading(), content));
                continue;
            }
            List<String> slices = splitWithOverlap(body, safeSize, safeOverlap);
            for (String slice : slices) {
                if (slice.isBlank()) continue;
                String content = sec.heading().isBlank() ? slice : sec.heading() + "\n" + slice;
                result.add(new TextChunk(index++, sec.heading(), content));
            }
        }
        return result;
    }

    private List<String> splitWithOverlap(String text, int chunkSize, int overlap) {
        List<String> slices = new ArrayList<>();
        int len = text.length();
        int start = 0;
        while (start < len) {
            int end = Math.min(len, start + chunkSize);
            if (end < len) {
                int splitAt = findNaturalBreak(text, start + chunkSize / 2, end);
                if (splitAt > start) {
                    end = splitAt;
                }
            }
            slices.add(text.substring(start, end).trim());
            if (end >= len) {
                break;
            }
            start = Math.max(start + 1, end - overlap);
        }
        return slices;
    }

    private int findNaturalBreak(String text, int minPos, int maxPos) {
        for (int i = maxPos; i > minPos; i--) {
            char ch = text.charAt(i - 1);
            if (ch == '\n' || ch == '。' || ch == '；' || ch == '！' || ch == '？' || ch == '.') {
                return i;
            }
        }
        return maxPos;
    }

    private record Section(String heading, String body) {
    }
}
