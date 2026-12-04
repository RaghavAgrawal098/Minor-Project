package com.kyro.exam.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class ExamDtos {
    private ExamDtos() {}

    public record ExamRequest(
            @NotBlank(message = "Title is required.") @Size(min = 3, max = 200, message = "Title must be between 3 and 200 characters.") String title,
            @Size(max = 4000) String description,
            @Size(max = 120) String subject,
            Long classroomId,
            @NotBlank(message = "Start date/time is required.") String startsAt,
            @NotBlank(message = "End date/time is required.") String endsAt,
            @NotNull(message = "Duration is required.") @Min(value = 1, message = "Duration must be at least 1 minute.") @Max(value = 1440) Integer durationMinutes,
            @NotNull @DecimalMin(value = "0.00", message = "Passing marks cannot be negative.") BigDecimal passingMarks,
            boolean negativeMarkingEnabled,
            @DecimalMin(value = "0.00", message = "Negative mark value cannot be negative.") BigDecimal negativeMarkValue,
            @Pattern(regexp = "immediate|after_end|manual", message = "Invalid result visibility.") String resultVisibility) {}

    public record TeacherExamResponse(Long id, String title, String description, String subject, String status,
                                      Integer durationMinutes, BigDecimal maxMarks, BigDecimal passingMarks,
                                      boolean negativeMarkingEnabled, BigDecimal negativeMarkValue, String resultVisibility,
                                      boolean resultsReleased, long questionsCount, Long classroomId,
                                      OffsetDateTime startsAt, OffsetDateTime endsAt) {}

    public record StudentExamResponse(Long id, String title, String subject, String status, Integer durationMinutes,
                                      BigDecimal maxMarks, BigDecimal passingMarks, OffsetDateTime startsAt, OffsetDateTime endsAt,
                                      String attemptStatus, boolean open) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AttemptResponse(Long id, String status, OffsetDateTime startedAt, OffsetDateTime deadlineAt, OffsetDateTime serverTime,
                                  BigDecimal score, BigDecimal percentage, Boolean passed) {}

    public record StudentOption(Long id, String text) {}

    public record StudentQuestion(Long id, String text, BigDecimal marks, List<StudentOption> options) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record StudentExamDetailResponse(Long id, String title, String subject, String status, Integer durationMinutes,
                                            BigDecimal maxMarks, BigDecimal passingMarks, OffsetDateTime startsAt, OffsetDateTime endsAt,
                                            AttemptResponse attempt, int questionsCount, List<StudentQuestion> questions,
                                            Map<Long, Long> answers) {}

    public record SaveAnswerRequest(
            @NotNull(message = "questionId is required") @JsonAlias("question_id") Long questionId,
            @JsonAlias("option_id") Long optionId) {}

    public record SaveAnswerResponse(String status, Long savedOptionId) {}

    public record AttemptStatusResponse(String status, OffsetDateTime deadlineAt, OffsetDateTime serverTime, long answeredCount) {}

    public record StudentResultResponse(boolean visible, AttemptResponse attempt) {}

    public record ResultRow(Long attemptId, Long studentId, String studentName, String studentEmail, String status,
                            BigDecimal score, BigDecimal percentage, Boolean passed, OffsetDateTime startedAt, OffsetDateTime submittedAt) {}

    public record OptionRequest(@NotBlank(message = "Option text cannot be blank.") @Size(max = 500) String text, boolean correct) {}

    public record QuestionRequest(
            @NotBlank(message = "Question text is required.") @Size(max = 5000) String text,
            @NotNull @DecimalMin(value = "0.01", message = "Marks must be greater than zero.") BigDecimal marks,
            @NotNull @Size(min = 2, max = 6, message = "Between 2 and 6 options required.") List<@Valid OptionRequest> options) {}

    public record TeacherOption(Long id, String text, boolean correct) {}

    public record TeacherQuestion(Long id, String text, BigDecimal marks, int orderIndex, List<TeacherOption> options) {}

    public record ImportIssue(int line, String question, String reason) {}

    public record ImportResult(int addedCount, List<ImportIssue> skipped) {}

    public record ReleaseResponse(boolean resultsReleased) {}
}
