package com.backend.devflow.mapper;

import com.backend.devflow.models.IssueComment;
import com.backend.devflow.models.User;
import com.backend.devflow.request.IssueCommentRequest;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.assertj.core.api.Assertions.assertThat;

class IssueCommentMapperTest {

    private final IssueCommentMapper mapper = Mappers.getMapper(IssueCommentMapper.class);

    @Test
    void toEntity_setsIssueAuthorAndTrimmedBodyWithFreshPublicId() {
        User author = new User();
        author.setId(10L);

        IssueComment comment = mapper.toEntity(new IssueCommentRequest("  hello  "), 7L, author);

        assertThat(comment.getIssueId()).isEqualTo(7L);
        assertThat(comment.getAuthor()).isSameAs(author);
        assertThat(comment.getBody()).isEqualTo("hello");
        assertThat(comment.getPublicId()).isNotNull();
        assertThat(comment.getDeletedAt()).isNull();
        assertThat(mapper.toEntity(new IssueCommentRequest("x"), 7L, author).getPublicId())
                .isNotEqualTo(comment.getPublicId());
    }
}
