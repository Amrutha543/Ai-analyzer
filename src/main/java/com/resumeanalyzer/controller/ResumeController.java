package com.resumeanalyzer.controller;

import com.resumeanalyzer.dto.AnalysisResult;
import com.resumeanalyzer.service.AIFeedbackService;
import com.resumeanalyzer.service.ResumeAnalyzerService;
import com.resumeanalyzer.service.ResumeParserService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api")
public class ResumeController {

    private final ResumeParserService parserService;
    private final ResumeAnalyzerService analyzerService;
    private final AIFeedbackService aiFeedbackService;

    public ResumeController(ResumeParserService parserService,
                             ResumeAnalyzerService analyzerService,
                             AIFeedbackService aiFeedbackService) {
        this.parserService = parserService;
        this.analyzerService = analyzerService;
        this.aiFeedbackService = aiFeedbackService;
    }

    /**
     * Analyzes an uploaded resume. Accepts a resume file (.pdf, .docx, .txt),
     * an optional job description string to score keyword match against,
     * and an optional flag to request AI-generated feedback via the
     * Anthropic API.
     */
    @PostMapping(value = "/analyze", consumes = "multipart/form-data")
    public AnalysisResult analyze(
            @RequestParam("resume") MultipartFile resume,
            @RequestParam(value = "jobDescription", required = false) String jobDescription,
            @RequestParam(value = "includeAiFeedback", defaultValue = "false") boolean includeAiFeedback
    ) throws IOException {

        if (resume.isEmpty()) {
            throw new IllegalArgumentException("No resume file was uploaded.");
        }

        String resumeText = parserService.extractText(resume);
        if (resumeText.isBlank()) {
            throw new IllegalArgumentException("Could not extract any text from the resume file.");
        }

        AnalysisResult result = analyzerService.analyze(resumeText, jobDescription);

        if (includeAiFeedback) {
            String feedback = aiFeedbackService.generateFeedback(resumeText, jobDescription);
            result = new AnalysisResult(
                    result.wordCount(), result.sectionsFound(), result.missingSections(),
                    result.contactInfo(), result.skillsFound(), result.totalSkillsFound(),
                    result.bulletCount(), result.weakPhraseHits(), result.strongVerbCount(),
                    result.quantifiedBulletRatio(), result.jobMatchScore(), result.missingJobKeywords(),
                    result.scores(), result.overallScore(), result.grade(), result.suggestions(),
                    feedback
            );
        }

        return result;
    }

    @GetMapping("/ai-status")
    public AiStatus aiStatus() {
        return new AiStatus(aiFeedbackService.isEnabled());
    }

    public record AiStatus(boolean enabled) {
    }
}
