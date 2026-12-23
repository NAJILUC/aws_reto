package com.pragma.sonnarapi.api.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
public class PersonResponse {

    private Long id;
    private String identificationNumber;
    private String name;
    private String email;
}
