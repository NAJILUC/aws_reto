package com.pragma.sonnarapi.model.person.gateways;

import com.pragma.sonnarapi.model.person.Person;

public interface PersonRepository {

    Person save(Person person);

    Person findPersonByIdentificationNumber(String identificationNumber);
}
