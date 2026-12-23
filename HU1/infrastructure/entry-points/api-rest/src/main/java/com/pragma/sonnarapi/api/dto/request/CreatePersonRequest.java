package com.pragma.sonnarapi.api.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreatePersonRequest {

    @NotBlank(message = "Campo obligatorio")
    private String name;
    @NotBlank(message = "Campo obligatorio")
    @Pattern(
            regexp = "^\\d+$",
            message = "Solo permite valores numericos")
    private String identificationNumber;
    @NotBlank(message = "Campo obligatorio")
    @Email
    private String email;
}
