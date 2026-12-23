package com.pragma.sonnarapi.api;

import com.pragma.sonnarapi.api.dto.request.CreatePersonRequest;
import com.pragma.sonnarapi.api.dto.response.PersonResponse;
import com.pragma.sonnarapi.api.handler.PersonHandler;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = "/persons", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class ApiRest {

    private final PersonHandler personHandler;

    @PostMapping
    public ResponseEntity<PersonResponse> createPerson(@Valid @RequestBody CreatePersonRequest createPersonRequest) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(personHandler.createPerson(createPersonRequest));
    }

    @GetMapping("/identification-number")
    public ResponseEntity<PersonResponse> getPersonByIdentificationNumber(
            @RequestParam(name = "identificationNumber") String identificationNumber) {
        PersonResponse person = personHandler.getPersonByIdentificationNumber(identificationNumber);
        return ResponseEntity
                .status(person != null ? HttpStatus.OK : HttpStatus.NOT_FOUND)
                .body(person);
    }

}
