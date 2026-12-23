package com.pragma.sonnarapi.jpa;

import com.pragma.sonnarapi.jpa.entity.PersonEntity;
import com.pragma.sonnarapi.jpa.helper.AdapterOperations;
import com.pragma.sonnarapi.model.person.Person;
import com.pragma.sonnarapi.model.person.gateways.PersonRepository;
import org.reactivecommons.utils.ObjectMapper;
import org.springframework.stereotype.Repository;

@Repository
public class PersonJPARepositoryAdapter extends AdapterOperations<Person, PersonEntity, Long, PersonJPARepository>
        implements PersonRepository {

    public PersonJPARepositoryAdapter(PersonJPARepository repository, ObjectMapper mapper) {
        /**
         *  Could be use mapper.mapBuilder if your domain model implement builder pattern
         *  super(repository, mapper, d -> mapper.mapBuilder(d,ObjectModel.ObjectModelBuilder.class).build());
         *  Or using mapper.map with the class of the object model
         */
        super(repository, mapper, d -> mapper.map(d, Person.class));
    }

    @Override
    public Person findPersonByIdentificationNumber(String identificationNumber) {
        return toEntity(repository.findByIdentificationNumber(identificationNumber));
    }
}
