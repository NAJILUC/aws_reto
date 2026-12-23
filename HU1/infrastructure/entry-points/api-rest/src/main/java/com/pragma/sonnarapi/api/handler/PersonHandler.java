package com.pragma.sonnarapi.api.handler;

import com.pragma.sonnarapi.api.dto.request.CreatePersonRequest;
import com.pragma.sonnarapi.api.dto.response.PersonResponse;
import com.pragma.sonnarapi.api.mapper.request.PersonRequestMapper;
import com.pragma.sonnarapi.api.mapper.response.PersonResponseMapper;
import com.pragma.sonnarapi.model.person.Person;
import com.pragma.sonnarapi.usecase.person.PersonUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PersonHandler {

    private final PersonUseCase personUseCase;
    private final PersonRequestMapper personRequestMapper;
    private final PersonResponseMapper personResponseMapper;

    public PersonResponse createPerson(CreatePersonRequest createPersonRequest) {
        Person person = personRequestMapper.toPerson(createPersonRequest);
        return personResponseMapper.toPersonResponse(personUseCase.createPerson(person));
    }

    public PersonResponse getPersonByIdentificationNumber(String identificationNumber) {
        Person person = personUseCase.findPersonByIdentificationNumber(identificationNumber);
        return personResponseMapper.toPersonResponse(person);
    }
}
