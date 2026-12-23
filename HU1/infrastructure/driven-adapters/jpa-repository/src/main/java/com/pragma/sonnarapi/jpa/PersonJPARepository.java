package com.pragma.sonnarapi.jpa;

import com.pragma.sonnarapi.jpa.entity.PersonEntity;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.QueryByExampleExecutor;

public interface PersonJPARepository extends CrudRepository<PersonEntity, Long>, QueryByExampleExecutor<PersonEntity> {

    PersonEntity findByIdentificationNumber(String identificationNumber);
}
