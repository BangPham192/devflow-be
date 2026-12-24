package com.backend.devflow.mapper;

import com.backend.devflow.dtos.IssueCommentDto;
import com.backend.devflow.models.IssueComment;
import com.backend.devflow.models.User;
import com.backend.devflow.request.IssueCommentRequest;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring",
        imports = java.util.UUID.class)
public interface IssueCommentMapper {
    @Mapping(target = "authorId", source = "author.publicId")
    @Mapping(target = "authorName", source = "author.username")
    IssueCommentDto toDto(IssueComment comment);

    @Mapping(target = "publicId", expression = "java(UUID.randomUUID())")
    @Mapping(target = "issueId", source = "issueId")
    @Mapping(target = "author", source = "author")
    @Mapping(target = "body", expression = "java(request.getBody().trim())")
    IssueComment toEntity(IssueCommentRequest request, Long issueId, User author);
}
