package com.backend.devflow.mapper;

import com.backend.devflow.dtos.IssueDto;
import com.backend.devflow.models.Issue;
import com.backend.devflow.request.IssueCreateRequest;
import com.backend.devflow.request.IssueUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(componentModel = "spring",
        imports = java.util.UUID.class)
public interface IssueMapper {
    @Mapping(target = "reporterId", source = "reporter.publicId")
    @Mapping(target = "assigneeId", source = "assignee.publicId")
    @Mapping(target = "reporterName", source = "reporter.username")
    @Mapping(target = "assigneeName", source = "assignee.username")
    IssueDto toDto(Issue issue);

    @Mapping(target = "publicId", expression = "java(UUID.randomUUID())")
    Issue toEntity(IssueCreateRequest request);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "version", ignore = true)
    void update(@MappingTarget Issue issue, IssueUpdateRequest request);
}
