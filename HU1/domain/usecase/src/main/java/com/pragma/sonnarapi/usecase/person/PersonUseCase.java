package com.pragma.sonnarapi.usecase.person;

import com.pragma.sonnarapi.model.person.Person;
import com.pragma.sonnarapi.model.person.gateways.PersonRepository;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class PersonUseCase {

    private final PersonRepository personRepository;

    public Person createPerson(Person person) {
        return personRepository.save(person);
    }

    public Person findPersonByIdentificationNumber(String identificationNumber) {
        return personRepository.findPersonByIdentificationNumber(identificationNumber);
    }
}
