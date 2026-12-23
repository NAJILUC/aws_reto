package com.pragma.sonnarapi.api.mapper.request;

import com.pragma.sonnarapi.api.dto.request.CreatePersonRequest;
import com.pragma.sonnarapi.model.person.Person;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.IGNORE,
        unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface PersonRequestMapper {

    Person toPerson(CreatePersonRequest createPersonRequest);
}
