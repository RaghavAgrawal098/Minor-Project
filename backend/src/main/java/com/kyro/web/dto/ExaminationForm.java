package com.kyro.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class ExaminationForm {

    @NotBlank(message = "Title is required.")
    @Size(min = 3, max = 200, message = "Title must be between 3 and 200 characters.")
    private String title;

    @Size(max = 4000)
    private String description;

    @Size(max = 120)
    private String subject;

    private Long classroomId;

    @NotBlank(message = "Start date/time is required.")
    private String startsAt;

    @NotBlank(message = "End date/time is required.")
    private String endsAt;

    @NotNull(message = "Duration is required.")
    @Min(value = 1, message = "Duration must be at least 1 minute.")
    private Integer durationMinutes = 30;

    @NotNull(message = "Passing marks is required.")
    @DecimalMin(value = "0.00", message = "Passing marks cannot be negative.")
    private BigDecimal passingMarks = BigDecimal.ZERO;

    private boolean negativeMarkingEnabled = false;

    @DecimalMin(value = "0.00", message = "Negative mark value cannot be negative.")
    private BigDecimal negativeMarkValue = BigDecimal.ZERO;

    @NotBlank(message = "Result visibility is required.")
    private String resultVisibility = "immediate";

    public void setClassroom_id(Long id) { this.classroomId = id; }
    public void setStarts_at(String s) { this.startsAt = s; }
    public void setEnds_at(String s) { this.endsAt = s; }
    public void setDuration_minutes(Integer d) { this.durationMinutes = d; }
    public void setPassing_marks(BigDecimal p) { this.passingMarks = p; }
    public void setNegative_marking_enabled(boolean n) { this.negativeMarkingEnabled = n; }
    public void setNegative_mark_value(BigDecimal v) { this.negativeMarkValue = v; }
    public void setResult_visibility(String v) { this.resultVisibility = v; }
}
