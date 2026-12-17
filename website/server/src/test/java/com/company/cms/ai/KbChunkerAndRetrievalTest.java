package com.company.cms.ai;

import com.company.cms.ai.service.KbChunker;
import com.company.cms.ai.service.KbRetrievalService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KbChunkerAndRetrievalTest {

    private final KbChunker chunker = new KbChunker();

    @Test
    void chunksByHeadingAndRespectsSizeLimitWithOverlap() {
        StringBuilder longBody = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            longBody.append("供应链数字化系统支持内贸及外贸进出口订单自动拆分与全流程追踪。");
        }
        String markdown = """
                ## 订单与货代协同
                %s

                ## W300 智能手表
                W300 融合定位智能手表支持工单派发、定位打卡与语音回执，适用于城市环卫与产线调度。
                """.formatted(longBody);

        List<KbChunker.TextChunk> chunks = chunker.chunk(markdown, 420, 60);
        assertTrue(chunks.size() >= 3, "Long section should be split into multiple chunks");
        assertEquals("订单与货代协同", chunks.get(0).heading());
        assertEquals("W300 智能手表", chunks.get(chunks.size() - 1).heading());
        assertTrue(chunks.get(chunks.size() - 1).content().contains("工单派发"));
    }

    @Test
    void keywordOverlapScoresRelevantChineseAndEnglishTermsHigher() {
        String relevant = "W300 融合定位智能手表支持城市环卫 6000 人智能工单与派单回执。";
        String unrelated = "公司成立于 2023 年 8 月，拥有多项软件著作权。";

        double sRel = KbRetrievalService.computeKeywordOverlap("W300 智能手表 工单", relevant);
        double sUnrel = KbRetrievalService.computeKeywordOverlap("W300 智能手表 工单", unrelated);

        assertTrue(sRel > 0.7, "Expected high overlap for relevant chunk, got " + sRel);
        assertTrue(sUnrel < 0.2, "Expected low overlap for unrelated chunk, got " + sUnrel);
    }

    @Test
    void cosineSimilarityWorksAndHandlesEdgeCases() {
        double same = KbRetrievalService.cosineSimilarity(List.of(1.0, 2.0, 3.0), List.of(1.0, 2.0, 3.0));
        double ortho = KbRetrievalService.cosineSimilarity(List.of(1.0, 0.0), List.of(0.0, 1.0));
        double mismatch = KbRetrievalService.cosineSimilarity(List.of(1.0, 2.0), List.of(1.0));

        assertEquals(1.0, same, 1e-6);
        assertEquals(0.0, ortho, 1e-6);
        assertEquals(0.0, mismatch, 1e-6);
        assertFalse(Double.isNaN(same));
    }
}
