package com.pragma.sonnarapi.api.mapper.response;

import com.pragma.sonnarapi.api.dto.response.PersonResponse;
import com.pragma.sonnarapi.model.person.Person;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.IGNORE,
        unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface PersonResponseMapper {

    PersonResponse toPersonResponse(Person person);
}
