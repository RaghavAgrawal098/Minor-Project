package com.kyro.exam.importing;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses a teacher-supplied PDF of MCQ questions into {@link ParsedQuestion}s.
 *
 * Expected format (one question per block):
 *
 *   1. What is the capital of France?
 *   A) London
 *   B) Paris *
 *   C) Berlin
 *   D) Madrid
 *   Marks: 2
 *
 * - Questions must start with a number followed by "." or ")".
 * - Options start with a single letter followed by ".", ")" or ":".
 * - The correct option is marked with a "*" anywhere on its line (leading or trailing).
 * - "Marks: n" is optional; defaults to 1 when omitted.
 */
@Service
public class PdfQuestionParser {

    private static final Pattern QUESTION_START = Pattern.compile("^\\s*\\d+[.)]\\s+(.*\\S)\\s*$");
    private static final Pattern OPTION_LINE = Pattern.compile("^\\s*(\\*)?\\s*[A-Za-z][.):]\\s*(.*?)\\s*(\\*)?\\s*$");
    private static final Pattern MARKS_LINE = Pattern.compile("(?i)^\\s*marks?\\s*[:=]\\s*(\\d+(?:\\.\\d+)?)\\s*$");

    public record ParsedOption(String text, boolean correct) {}

    public record ParsedQuestion(int sourceLineNumber, String text, BigDecimal marks, List<ParsedOption> options) {}

    public String extractText(InputStream pdfInput) throws IOException {
        try (PDDocument document = PDDocument.load(pdfInput)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        }
    }

    public List<ParsedQuestion> parse(String text) {
        List<ParsedQuestion> result = new ArrayList<>();
        String[] lines = text.split("\\r?\\n");

        StringBuilder currentText = null;
        List<ParsedOption> currentOptions = null;
        BigDecimal currentMarks = null;
        int currentLineNumber = -1;
        boolean sawOption = false;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) continue;

            Matcher qm = QUESTION_START.matcher(line);
            if (qm.matches()) {
                flush(result, currentText, currentOptions, currentMarks, currentLineNumber);
                currentText = new StringBuilder(qm.group(1).trim());
                currentOptions = new ArrayList<>();
                currentMarks = null;
                currentLineNumber = i + 1;
                sawOption = false;
                continue;
            }
            if (currentText == null) continue; // text before the first question number is ignored

            Matcher mm = MARKS_LINE.matcher(line);
            if (mm.matches()) {
                try {
                    currentMarks = new BigDecimal(mm.group(1));
                } catch (NumberFormatException ignored) {
                    // leave marks null -> defaults to 1 later
                }
                continue;
            }

            Matcher om = OPTION_LINE.matcher(line);
            if (om.matches()) {
                boolean correct = om.group(1) != null || om.group(3) != null;
                String optionText = om.group(2).trim();
                currentOptions.add(new ParsedOption(optionText, correct));
                sawOption = true;
                continue;
            }

            if (!sawOption) {
                // Question text wrapped onto a second line before any option appeared.
                currentText.append(' ').append(line.trim());
            }
            // Lines that are neither a new question, an option, nor a marks line once
            // options have started (stray footer/header text) are ignored.
        }
        flush(result, currentText, currentOptions, currentMarks, currentLineNumber);

        return result;
    }

    private void flush(List<ParsedQuestion> result, StringBuilder text, List<ParsedOption> options,
                        BigDecimal marks, int lineNumber) {
        if (text == null) return;
        BigDecimal resolvedMarks = marks != null ? marks : BigDecimal.ONE;
        result.add(new ParsedQuestion(lineNumber, text.toString(), resolvedMarks,
                options != null ? options : List.of()));
    }
}
