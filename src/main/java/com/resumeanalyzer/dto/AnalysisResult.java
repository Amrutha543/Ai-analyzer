package com.resumeanalyzer.dto;

import java.util.List;
import java.util.Map;

/**
 * The full result of analyzing a resume, serialized directly to JSON for
 * the frontend to render.
 */
public record AnalysisResult(
        int wordCount,
        List<String> sectionsFound,
        List<String> missingSections,
        ContactInfo contactInfo,
        Map<String, List<String>> skillsFound,
        int totalSkillsFound,
        int bulletCount,
        List<String> weakPhraseHits,
        int strongVerbCount,
        double quantifiedBulletRatio,
        Double jobMatchScore,
        List<String> missingJobKeywords,
        Map<String, Integer> scores,
        int overallScore,
        String grade,
        List<String> suggestions,
        String aiFeedback
) {
}
