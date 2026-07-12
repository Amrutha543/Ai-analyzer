package com.resumeanalyzer.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Extracts plain text from resume files, regardless of format.
 */
@Service
public class ResumeParserService {

    public String extractText(MultipartFile file) throws IOException {
        String filename = file.getOriginalFilename();
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Uploaded file has no name.");
        }

        String extension = extensionOf(filename);

        return switch (extension) {
            case "pdf" -> extractPdf(file.getInputStream());
            case "docx" -> extractDocx(file.getInputStream());
            case "txt" -> new String(file.getBytes(), StandardCharsets.UTF_8);
            default -> throw new IllegalArgumentException(
                    "Unsupported file type '." + extension + "'. Supported formats: .pdf, .docx, .txt");
        };
    }

    private String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot == -1 || dot == filename.length() - 1) {
            throw new IllegalArgumentException("File has no extension: " + filename);
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String extractPdf(InputStream inputStream) throws IOException {
        try (PDDocument document = PDDocument.load(inputStream)) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(document);
        }
    }

    private String extractDocx(InputStream inputStream) throws IOException {
        try (XWPFDocument document = new XWPFDocument(inputStream)) {
            StringBuilder sb = new StringBuilder();

            for (XWPFParagraph paragraph : document.getParagraphs()) {
                sb.append(paragraph.getText()).append('\n');
            }

            // Some resumes place content inside tables for layout purposes.
            for (XWPFTable table : document.getTables()) {
                String tableText = table.getRows().stream()
                        .flatMap(row -> row.getTableCells().stream())
                        .map(cell -> cell.getText())
                        .filter(text -> !text.isBlank())
                        .collect(Collectors.joining("\n"));
                if (!tableText.isBlank()) {
                    sb.append(tableText).append('\n');
                }
            }

            return sb.toString();
        }
    }
}
