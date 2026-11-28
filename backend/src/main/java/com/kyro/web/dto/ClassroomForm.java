package com.kyro.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ClassroomForm {

    @NotBlank(message = "Classroom name is required.")
    @Size(min = 2, max = 120, message = "Classroom name must be between 2 and 120 characters.")
    private String name;

    @Size(max = 120)
    private String subject;
}
