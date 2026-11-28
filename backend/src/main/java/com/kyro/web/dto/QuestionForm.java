package com.kyro.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class QuestionForm {

    @NotBlank(message = "Question text is required.")
    @Size(max = 4000)
    private String text;

    @NotNull(message = "Marks is required.")
    @DecimalMin(value = "0.01", message = "Marks must be positive.")
    private BigDecimal marks = BigDecimal.ONE;

    private List<String> optionText = new ArrayList<>();
    private Integer correctOption = -1;
}
