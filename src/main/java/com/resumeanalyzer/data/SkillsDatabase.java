package com.resumeanalyzer.data;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small curated database of common professional skills, grouped by
 * category. Used by the analyzer to detect which skills appear in a
 * resume's text. Extend these lists for your own field.
 */
public final class SkillsDatabase {

    private SkillsDatabase() {
    }

    public static final Map<String, List<String>> SKILLS_BY_CATEGORY = new LinkedHashMap<>();
    public static final Map<String, String> SKILL_TO_CATEGORY = new LinkedHashMap<>();

    static {
        SKILLS_BY_CATEGORY.put("Programming Languages", List.of(
                "python", "java", "javascript", "typescript", "c++", "c#", "go", "golang",
                "rust", "ruby", "php", "swift", "kotlin", "scala", "r", "matlab", "sql"
        ));
        SKILLS_BY_CATEGORY.put("Web / Frontend", List.of(
                "html", "css", "react", "angular", "vue", "next.js", "nextjs", "redux",
                "tailwind", "bootstrap", "webpack", "graphql", "rest api", "sass"
        ));
        SKILLS_BY_CATEGORY.put("Backend / Frameworks", List.of(
                "node.js", "nodejs", "express", "django", "flask", "fastapi", "spring",
                "spring boot", ".net", "asp.net", "laravel", "rails"
        ));
        SKILLS_BY_CATEGORY.put("Data / ML", List.of(
                "machine learning", "deep learning", "nlp", "computer vision",
                "pandas", "numpy", "scikit-learn", "tensorflow", "pytorch",
                "keras", "data analysis", "data visualization", "tableau", "power bi",
                "statistics", "a/b testing", "etl"
        ));
        SKILLS_BY_CATEGORY.put("Cloud / DevOps", List.of(
                "aws", "azure", "gcp", "google cloud", "docker", "kubernetes", "terraform",
                "ci/cd", "jenkins", "github actions", "ansible", "linux", "bash"
        ));
        SKILLS_BY_CATEGORY.put("Databases", List.of(
                "mysql", "postgresql", "postgres", "mongodb", "redis", "sqlite",
                "elasticsearch", "dynamodb", "oracle", "firebase"
        ));
        SKILLS_BY_CATEGORY.put("Tools / Practices", List.of(
                "git", "github", "gitlab", "jira", "agile", "scrum", "kanban",
                "unit testing", "tdd", "microservices", "system design", "api design"
        ));
        SKILLS_BY_CATEGORY.put("Soft Skills", List.of(
                "leadership", "communication", "teamwork", "problem solving", "mentoring",
                "project management", "stakeholder management", "cross-functional"
        ));

        SKILLS_BY_CATEGORY.forEach((category, skills) ->
                skills.forEach(skill -> SKILL_TO_CATEGORY.put(skill, category)));
    }
}
