package com.resumeanalyzer.service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A small, dependency-free TF-IDF + cosine similarity implementation used to
 * score how closely a resume matches a job description. This mirrors what a
 * library like scikit-learn's TfidfVectorizer does, at a scale appropriate
 * for comparing two documents.
 */
public class JobMatchUtil {

    private static final Pattern WORD_PATTERN = Pattern.compile("[a-zA-Z][a-zA-Z0-9+#./-]{1,}");

    private static final Set<String> STOPWORDS = Set.of(
            "a", "an", "the", "and", "or", "but", "if", "then", "so", "of", "in", "on",
            "at", "to", "for", "with", "by", "as", "is", "are", "was", "were", "be", "been",
            "being", "this", "that", "these", "those", "it", "its", "we", "you", "your",
            "our", "have", "has", "had", "from", "will", "would", "can", "could", "should",
            "not", "no", "do", "does", "did", "into", "out", "up", "down", "about", "over",
            "such", "than", "also", "more", "most", "other", "some", "any", "all", "each",
            "may", "must", "who", "what", "which", "their", "they", "them", "us", "he", "she"
    );

    // Generic job-posting boilerplate — can score highly under plain TF-IDF
    // ("excellent", "hiring") but isn't a useful "keyword to add" suggestion.
    private static final Set<String> BOILERPLATE = Set.of(
            "strong", "requirements", "tools", "working", "hiring", "excellent",
            "familiarity", "development", "experience", "years", "team", "role",
            "join", "responsibilities", "skills", "preferred", "plus", "ability",
            "including", "environment", "opportunity", "candidate", "looking",
            "work", "new", "high", "related", "knowledge", "understanding"
    );

    public record MatchResult(double similarityScore, List<String> missingKeywords) {
    }

    public static MatchResult match(String resumeText, String jobText) {
        List<String> resumeTokens = tokenize(resumeText);
        List<String> jobTokens = tokenize(jobText);

        Map<String, Integer> resumeTf = termFrequency(resumeTokens);
        Map<String, Integer> jobTf = termFrequency(jobTokens);

        Set<String> vocabulary = new HashSet<>();
        vocabulary.addAll(resumeTf.keySet());
        vocabulary.addAll(jobTf.keySet());

        // IDF over this 2-document corpus: idf(t) = ln(2 / df(t)) + 1
        Map<String, Double> idf = new HashMap<>();
        for (String term : vocabulary) {
            int df = (resumeTf.containsKey(term) ? 1 : 0) + (jobTf.containsKey(term) ? 1 : 0);
            idf.put(term, Math.log(2.0 / df) + 1.0);
        }

        Map<String, Double> resumeVector = tfidfVector(resumeTf, idf);
        Map<String, Double> jobVector = tfidfVector(jobTf, idf);

        double similarity = cosineSimilarity(resumeVector, jobVector);

        List<String> missing = jobVector.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .map(Map.Entry::getKey)
                .filter(term -> !resumeTf.containsKey(term))
                .filter(term -> !BOILERPLATE.contains(term))
                .limit(10)
                .toList();

        return new MatchResult(Math.round(similarity * 1000.0) / 10.0, missing);
    }

    private static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = WORD_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String token = matcher.group();
            if (!STOPWORDS.contains(token) && token.length() > 1) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    private static Map<String, Integer> termFrequency(List<String> tokens) {
        Map<String, Integer> tf = new HashMap<>();
        for (String token : tokens) {
            tf.merge(token, 1, Integer::sum);
        }
        return tf;
    }

    private static Map<String, Double> tfidfVector(Map<String, Integer> tf, Map<String, Double> idf) {
        Map<String, Double> vector = new HashMap<>();
        int totalTerms = tf.values().stream().mapToInt(Integer::intValue).sum();
        if (totalTerms == 0) {
            return vector;
        }
        for (Map.Entry<String, Integer> entry : tf.entrySet()) {
            double normalizedTf = (double) entry.getValue() / totalTerms;
            vector.put(entry.getKey(), normalizedTf * idf.getOrDefault(entry.getKey(), 0.0));
        }
        return vector;
    }

    private static double cosineSimilarity(Map<String, Double> a, Map<String, Double> b) {
        Set<String> terms = new HashSet<>(a.keySet());
        terms.retainAll(b.keySet());

        double dotProduct = 0.0;
        for (String term : terms) {
            dotProduct += a.get(term) * b.get(term);
        }

        double normA = Math.sqrt(a.values().stream().mapToDouble(v -> v * v).sum());
        double normB = Math.sqrt(b.values().stream().mapToDouble(v -> v * v).sum());

        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return dotProduct / (normA * normB);
    }
}
