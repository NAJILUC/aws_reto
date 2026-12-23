package com.pragma.sonnarapi.model.person;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class Person {

    private Long id;
    private String identificationNumber;
    private String name;
    private String email;
}
