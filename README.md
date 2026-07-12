# AI Resume Analyzer — Full-Stack Java

A full-stack resume grading tool: a Spring Boot REST API backend (parsing,
scoring, and **AI feedback via the Anthropic API**) with a vanilla HTML/CSS/JS
frontend served by the same application. Single `mvn spring-boot:run`, one
deployable jar, no separate frontend build step.

## Features

- **Multi-format parsing**: `.pdf` (Apache PDFBox), `.docx` (Apache POI), `.txt`
- **Section detection**: Summary, Experience, Education, Skills, Projects, Certifications
- **Contact info extraction**: email, phone, LinkedIn, GitHub (regex)
- **Skill extraction**: ~100 categorized technical & soft skills
- **Bullet quality analysis**: strong action verbs vs. weak phrases ("responsible for"),
  and how many bullets contain a quantified result (%, $, numbers)
- **Length check**: flags resumes that are too short or too long
- **Job description match**: a from-scratch TF-IDF + cosine similarity implementation
  (`JobMatchUtil`) scores the resume against a pasted job posting and flags
  important missing keywords — no ML library dependency required
- **AI-powered feedback (API integration)**: calls the **Anthropic Messages API**
  (`claude-sonnet-5`) to generate a short paragraph of qualitative feedback that
  goes beyond rule-based checks — tone, clarity, prioritization — optionally
  informed by the target job description
- **Weighted overall score (0–100)** with a letter grade
- **Frontend**: single-page UI styled as a graded report card, calls the API via `fetch`

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 17, Spring Boot 3.2, Maven |
| PDF/DOCX parsing | Apache PDFBox, Apache POI |
| AI integration | Anthropic Messages API (`java.net.http.HttpClient`, no SDK dependency) |
| Frontend | Vanilla HTML/CSS/JS (static resources served by Spring Boot) |

## Project structure

```
resume-analyzer-java/
├── pom.xml
├── src/main/java/com/resumeanalyzer/
│   ├── ResumeAnalyzerApplication.java     # entry point
│   ├── controller/ResumeController.java   # REST endpoints
│   ├── service/
│   │   ├── ResumeParserService.java       # PDF/DOCX/TXT extraction
│   │   ├── ResumeAnalyzerService.java     # section/skill/bullet scoring
│   │   ├── JobMatchUtil.java              # TF-IDF cosine similarity
│   │   └── AIFeedbackService.java         # Anthropic API integration
│   ├── data/SkillsDatabase.java           # categorized skills list
│   ├── dto/                               # AnalysisResult, ContactInfo, ErrorResponse
│   └── exception/GlobalExceptionHandler.java
├── src/main/resources/
│   ├── application.properties
│   └── static/                            # frontend: index.html, css/, js/
└── samples/                               # sample resume + job description for testing
```

## Setup

Requires **Java 17+** and **Maven**. This project could not be build-tested inside
this sandboxed environment (no access to Maven Central here), so double-check the
first build locally — it's standard Spring Boot and should resolve cleanly.

```bash
cd resume-analyzer-java

# (optional) enable AI feedback — get a key at console.anthropic.com
export ANTHROPIC_API_KEY=sk-ant-...

mvn spring-boot:run
```

Then open **http://localhost:8080** in a browser.

Without `ANTHROPIC_API_KEY` set, the app still works fully — the "Include
AI-generated feedback" checkbox is just disabled, and everything else (parsing,
scoring, job match) runs locally with no external calls.

## API

### `POST /api/analyze`

`multipart/form-data`:

| Field | Type | Required | Description |
|---|---|---|---|
| `resume` | file | yes | `.pdf`, `.docx`, or `.txt`, up to 10MB |
| `jobDescription` | text | no | Job posting text to score keyword match against |
| `includeAiFeedback` | boolean | no | If `true`, calls the Anthropic API for extra feedback |

```bash
curl -X POST http://localhost:8080/api/analyze \
  -F "resume=@samples/sample_resume.txt" \
  -F "jobDescription=@samples/sample_job_description.txt;type=text/plain" \
  -F "includeAiFeedback=true"
```

Returns a JSON `AnalysisResult` — score breakdown, sections found/missing,
contact info, skills by category, bullet stats, job match score + missing
keywords, suggestions, and (if requested) `aiFeedback`.

### `GET /api/ai-status`

Returns `{ "enabled": true|false }` — whether an Anthropic API key is configured.
The frontend uses this to enable/disable the AI feedback checkbox.

## How scoring works

The overall score averages six category scores (five without a job description):

| Category | What it measures |
|---|---|
| Sections | Are standard resume sections present? |
| Contact Info | Email / phone / LinkedIn found? |
| Skills Coverage | How many recognizable skills appear? |
| Bullet Quality | Strong verbs, quantified results, no weak phrases |
| Length | Roughly 400–800 words (~1–2 pages)? |
| Job Description Match | TF-IDF similarity to the pasted job posting |

This is a heuristic, structure/keyword-based analysis, not a trained ML
classifier — it catches common ATS and resume-writing issues. The AI feedback
step is where genuinely qualitative, contextual review comes from.

## Ideas for extending this project

- Persist analyses to a database (Spring Data JPA + Postgres) with a history view
- Add authentication (Spring Security) so users can save multiple resume versions
- Stream the AI feedback response token-by-token instead of waiting for the full reply
- Swap the hand-rolled TF-IDF for a proper embeddings-based semantic match
  (e.g. call an embeddings endpoint and compare vectors)
- Add PDF layout inspection (multi-column detection) for deeper ATS-friendliness checks
- Containerize with a `Dockerfile` + multi-stage Maven build
