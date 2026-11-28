package com.kyro.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AddStudentForm {

    @NotBlank(message = "Student email is required.")
    @Email(message = "Please enter a valid email address.")
    @Size(max = 254)
    private String email;
}
