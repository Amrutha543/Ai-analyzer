package com.resumeanalyzer.service;

import com.resumeanalyzer.data.SkillsDatabase;
import com.resumeanalyzer.dto.AnalysisResult;
import com.resumeanalyzer.dto.ContactInfo;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Core resume analysis logic: section detection, contact info extraction,
 * skill extraction, bullet-quality checks, length checks, optional job
 * description matching, and weighted scoring.
 */
@Service
public class ResumeAnalyzerService {

    private static final Map<String, List<String>> SECTION_HEADERS = new LinkedHashMap<>();

    static {
        SECTION_HEADERS.put("contact", List.of("contact", "contact information"));
        SECTION_HEADERS.put("summary", List.of("summary", "objective", "professional summary", "profile"));
        SECTION_HEADERS.put("experience", List.of(
                "experience", "work experience", "professional experience",
                "employment history", "work history"));
        SECTION_HEADERS.put("education", List.of("education", "academic background"));
        SECTION_HEADERS.put("skills", List.of("skills", "technical skills", "core competencies", "competencies"));
        SECTION_HEADERS.put("projects", List.of("projects", "personal projects", "academic projects"));
        SECTION_HEADERS.put("certifications", List.of("certifications", "certificates", "licenses"));
    }

    private static final List<String> WEAK_PHRASES = List.of(
            "responsible for", "worked on", "helped with", "duties included",
            "involved in", "was tasked with", "assisted with", "in charge of");

    private static final Set<String> STRONG_ACTION_VERBS = Set.of(
            "achieved", "built", "created", "designed", "developed", "drove",
            "engineered", "founded", "grew", "implemented", "improved", "increased",
            "launched", "led", "managed", "optimized", "reduced", "resolved",
            "scaled", "shipped", "spearheaded", "streamlined", "delivered",
            "automated", "architected", "negotiated", "mentored", "orchestrated");

    private static final Pattern EMAIL_RE = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+");
    private static final Pattern PHONE_RE = Pattern.compile(
            "(\\+?\\d{1,3}[\\s.-]?)?\\(?\\d{3,4}\\)?[\\s.-]?\\d{3,4}[\\s.-]?\\d{3,4}");
    private static final Pattern LINKEDIN_RE = Pattern.compile("linkedin\\.com/in/[\\w-]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern GITHUB_RE = Pattern.compile("github\\.com/[\\w-]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern QUANTIFIED_RE = Pattern.compile(
            "\\b\\d+(\\.\\d+)?\\s?(%|percent|x\\b|k\\b|million|thousand|\\$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BULLET_LINE_RE = Pattern.compile("^\\s*[•\\-*▪●]\\s+");

    public AnalysisResult analyze(String resumeText, String jobText) {
        String textLower = resumeText.toLowerCase(Locale.ROOT);
        List<String> lines = resumeText.lines().toList();

        int wordCount = resumeText.isBlank() ? 0 : resumeText.trim().split("\\s+").length;

        List<String> sectionsFound = new ArrayList<>();
        List<String> missingSections = new ArrayList<>();
        findSections(textLower, sectionsFound, missingSections);

        ContactInfo contactInfo = extractContactInfo(resumeText);

        // A labeled "Contact" heading isn't required if contact details were
        // actually found (most resumes list them in the header, unlabeled).
        if (contactInfo.email() != null || contactInfo.phone() != null) {
            if (!sectionsFound.contains("contact")) {
                sectionsFound.add("contact");
            }
            missingSections.remove("contact");
        }

        Map<String, List<String>> skillsFound = new LinkedHashMap<>();
        int totalSkillsFound = extractSkills(textLower, skillsFound);

        BulletStats bulletStats = analyzeBullets(lines);

        Double jobMatchScore = null;
        List<String> missingJobKeywords = List.of();
        if (jobText != null && !jobText.isBlank()) {
            JobMatchUtil.MatchResult matchResult = JobMatchUtil.match(resumeText, jobText);
            jobMatchScore = matchResult.similarityScore();
            missingJobKeywords = matchResult.missingKeywords();
        }

        Map<String, Integer> scores = computeScores(
                sectionsFound, missingSections, contactInfo, totalSkillsFound,
                bulletStats, wordCount, jobMatchScore);
        int overallScore = (int) Math.round(scores.values().stream()
                .mapToInt(Integer::intValue).average().orElse(0));

        List<String> suggestions = buildSuggestions(
                missingSections, contactInfo, totalSkillsFound, bulletStats,
                wordCount, jobMatchScore, missingJobKeywords);

        return new AnalysisResult(
                wordCount,
                sectionsFound,
                missingSections,
                contactInfo,
                skillsFound,
                totalSkillsFound,
                bulletStats.bulletCount(),
                bulletStats.weakPhraseHits(),
                bulletStats.strongVerbCount(),
                bulletStats.quantifiedRatio(),
                jobMatchScore,
                missingJobKeywords,
                scores,
                overallScore,
                gradeFor(overallScore),
                suggestions,
                null // AI feedback is filled in separately by AIFeedbackService
        );
    }

    private void findSections(String textLower, List<String> found, List<String> missing) {
        for (Map.Entry<String, List<String>> entry : SECTION_HEADERS.entrySet()) {
            String section = entry.getKey();
            boolean matched = false;
            for (String alias : entry.getValue()) {
                Pattern pattern = Pattern.compile(
                        "(?m)^\\s*" + Pattern.quote(alias) + "\\s*:?\\s*$");
                if (pattern.matcher(textLower).find()) {
                    matched = true;
                    break;
                }
            }
            if (matched) {
                found.add(section);
            } else {
                missing.add(section);
            }
        }
    }

    private ContactInfo extractContactInfo(String text) {
        Matcher email = EMAIL_RE.matcher(text);
        Matcher phone = PHONE_RE.matcher(text);
        Matcher linkedin = LINKEDIN_RE.matcher(text);
        Matcher github = GITHUB_RE.matcher(text);

        return new ContactInfo(
                email.find() ? email.group() : null,
                phone.find() ? phone.group().strip() : null,
                linkedin.find() ? linkedin.group() : null,
                github.find() ? github.group() : null
        );
    }

    private int extractSkills(String textLower, Map<String, List<String>> foundByCategory) {
        int total = 0;
        for (Map.Entry<String, String> entry : SkillsDatabase.SKILL_TO_CATEGORY.entrySet()) {
            String skill = entry.getKey();
            String category = entry.getValue();
            Pattern pattern = Pattern.compile("(?<![\\w])" + Pattern.quote(skill) + "(?![\\w])");
            if (pattern.matcher(textLower).find()) {
                foundByCategory.computeIfAbsent(category, k -> new ArrayList<>()).add(skill);
                total++;
            }
        }
        return total;
    }

    private record BulletStats(
            int bulletCount, List<String> weakPhraseHits, int strongVerbCount, double quantifiedRatio) {
    }

    private BulletStats analyzeBullets(List<String> lines) {
        List<String> bullets = lines.stream()
                .filter(line -> BULLET_LINE_RE.matcher(line).find())
                .toList();
        int bulletCount = bullets.size();

        List<String> weakHits = new ArrayList<>();
        for (String phrase : WEAK_PHRASES) {
            for (String bullet : bullets) {
                if (bullet.toLowerCase(Locale.ROOT).contains(phrase)) {
                    weakHits.add(phrase);
                    break;
                }
            }
        }

        int strongVerbCount = 0;
        int quantifiedCount = 0;
        for (String bullet : bullets) {
            String cleaned = BULLET_LINE_RE.matcher(bullet).replaceFirst("").strip().toLowerCase(Locale.ROOT);
            String firstWord = cleaned.isBlank() ? "" : cleaned.split("\\s+")[0].replaceAll("[.,]", "");
            if (STRONG_ACTION_VERBS.contains(firstWord)) {
                strongVerbCount++;
            }
            if (QUANTIFIED_RE.matcher(bullet).find()) {
                quantifiedCount++;
            }
        }

        double quantifiedRatio = bulletCount == 0 ? 0.0 : (double) quantifiedCount / bulletCount;
        return new BulletStats(bulletCount, weakHits, strongVerbCount, quantifiedRatio);
    }

    private Map<String, Integer> computeScores(
            List<String> sectionsFound, List<String> missingSections, ContactInfo contactInfo,
            int totalSkillsFound, BulletStats bulletStats, int wordCount, Double jobMatchScore) {

        Map<String, Integer> scores = new LinkedHashMap<>();

        int totalSections = SECTION_HEADERS.size();
        scores.put("Sections", Math.round(100f * (totalSections - missingSections.size()) / totalSections));

        int contactFieldsPresent = (contactInfo.email() != null ? 1 : 0) + (contactInfo.phone() != null ? 1 : 0);
        int linkedinBonus = contactInfo.linkedin() != null ? 10 : 0;
        scores.put("Contact Info", Math.min(100, Math.round(100f * contactFieldsPresent / 2) + linkedinBonus));

        scores.put("Skills Coverage", Math.min(100, Math.round(100f * totalSkillsFound / 15)));

        int bulletScore;
        if (bulletStats.bulletCount() > 0) {
            double verbRatio = (double) bulletStats.strongVerbCount() / bulletStats.bulletCount();
            double quantRatio = bulletStats.quantifiedRatio();
            int weakPenalty = Math.min(40, bulletStats.weakPhraseHits().size() * 10);
            bulletScore = (int) Math.round(100 * (0.5 * verbRatio + 0.5 * quantRatio)) - weakPenalty;
            bulletScore = Math.max(0, Math.min(100, bulletScore));
        } else {
            bulletScore = 0;
        }
        scores.put("Bullet Quality", bulletScore);

        int lengthScore;
        if (wordCount >= 400 && wordCount <= 800) {
            lengthScore = 100;
        } else if (wordCount < 400) {
            lengthScore = Math.max(30, Math.round(100f * wordCount / 400));
        } else {
            int overflow = wordCount - 800;
            lengthScore = Math.max(30, 100 - overflow / 20);
        }
        scores.put("Length", lengthScore);

        if (jobMatchScore != null) {
            scores.put("Job Description Match", Math.min(100, (int) Math.round(jobMatchScore * 2.2)));
        }

        return scores;
    }

    private List<String> buildSuggestions(
            List<String> missingSections, ContactInfo contactInfo, int totalSkillsFound,
            BulletStats bulletStats, int wordCount, Double jobMatchScore, List<String> missingJobKeywords) {

        List<String> suggestions = new ArrayList<>();

        if (!missingSections.isEmpty()) {
            String pretty = String.join(", ", missingSections.stream().map(this::titleCase).toList());
            suggestions.add("Add a clearly labeled section for: " + pretty + ".");
        }

        if (contactInfo.email() == null) {
            suggestions.add("No email address detected — make sure it's near the top of the resume.");
        }
        if (contactInfo.phone() == null) {
            suggestions.add("No phone number detected.");
        }
        if (contactInfo.linkedin() == null) {
            suggestions.add("Consider adding a LinkedIn URL for recruiters to find you easily.");
        }

        if (totalSkillsFound < 8) {
            suggestions.add("Fairly few recognizable technical/soft skills detected — consider adding "
                    + "a dedicated Skills section with specific tools and technologies.");
        }

        if (bulletStats.bulletCount() == 0) {
            suggestions.add("Use bullet points for experience/projects — they're far easier for "
                    + "both humans and ATS to scan.");
        } else {
            if ((double) bulletStats.strongVerbCount() / bulletStats.bulletCount() < 0.5) {
                suggestions.add("Start more bullets with strong action verbs (e.g. 'Built', 'Led', "
                        + "'Optimized') instead of passive or vague openers.");
            }
            if (bulletStats.quantifiedRatio() < 0.3) {
                suggestions.add("Quantify more achievements with numbers, percentages, or metrics "
                        + "(e.g. 'reduced load time by 40%') — this is one of the strongest ATS/recruiter signals.");
            }
        }

        if (!bulletStats.weakPhraseHits().isEmpty()) {
            String phrases = String.join(", ", new LinkedHashSet<>(bulletStats.weakPhraseHits()).stream()
                    .map(p -> "'" + p + "'").toList());
            suggestions.add("Replace weak phrases like " + phrases + " with direct, active language.");
        }

        if (wordCount < 400) {
            suggestions.add("Resume looks short — consider adding more detail on projects or achievements.");
        } else if (wordCount > 800) {
            suggestions.add("Resume looks long — aim to trim to roughly 1-2 pages (~400-800 words) for readability.");
        }

        if (jobMatchScore != null) {
            if (jobMatchScore < 40) {
                suggestions.add("Low similarity to the job description — tailor your resume's wording "
                        + "to better mirror the role's key terms.");
            }
            if (!missingJobKeywords.isEmpty()) {
                String keywords = String.join(", ", missingJobKeywords.subList(0, Math.min(8, missingJobKeywords.size())));
                suggestions.add("Job description emphasizes terms not found in your resume: " + keywords + ".");
            }
        }

        if (suggestions.isEmpty()) {
            suggestions.add("Strong resume overall — no major issues detected!");
        }

        return suggestions;
    }

    private String titleCase(String s) {
        String spaced = s.replace("_", " ");
        String[] words = spaced.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (!w.isEmpty()) {
                sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
            }
        }
        return sb.toString().strip();
    }

    private String gradeFor(int score) {
        if (score >= 85) return "A";
        if (score >= 70) return "B";
        if (score >= 55) return "C";
        if (score >= 40) return "D";
        return "F";
    }
}
