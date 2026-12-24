package com.backend.devflow.services;

import com.backend.devflow.exception.BaseException;
import com.backend.devflow.mapper.IssueCommentMapper;
import com.backend.devflow.models.*;
import com.backend.devflow.repository.IssueCommentRepository;
import com.backend.devflow.request.IssueCommentRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueCommentServiceTest {

    @Mock
    private IssueService issueService;
    @Mock
    private IssueCommentRepository commentRepository;
    @Mock
    private IssueCommentMapper commentMapper;
    @Mock
    private UserDetails currentUser;

    @InjectMocks
    private IssueCommentService commentService;

    private final UUID workspaceId = UUID.randomUUID();
    private final UUID projectId = UUID.randomUUID();
    private final UUID issueId = UUID.randomUUID();
    private final UUID commentId = UUID.randomUUID();
    private WorkspaceMember member;
    private IssueComment comment;

    @BeforeEach
    void setUp() {
        User caller = new User();
        caller.setId(10L);
        member = new WorkspaceMember();
        member.setUser(caller);
        member.setRoleName(WorkspaceRole.MEMBER);
        Issue issue = new Issue();
        issue.setId(7L);

        User someoneElse = new User();
        someoneElse.setId(11L);
        comment = new IssueComment();
        comment.setAuthor(someoneElse);
        comment.setBody("Original");

        when(issueService.requireWriteAccess(workspaceId, projectId, issueId, currentUser))
                .thenReturn(new IssueService.IssueAccess(member, issue));
        when(commentRepository.findByPublicIdAndIssueIdAndDeletedAtIsNull(commentId, 7L))
                .thenReturn(Optional.of(comment));
    }

    private void delete() {
        commentService.deleteComment(workspaceId, projectId, issueId, commentId, currentUser);
    }

    private static void assertForbidden(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BaseException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void updateComment_byAnotherUser_isForbiddenEvenForOwner() {
        member.setRoleName(WorkspaceRole.OWNER);

        assertForbidden(() -> commentService.updateComment(workspaceId, projectId, issueId, commentId,
                new IssueCommentRequest("Changed"), currentUser));
        assertThat(comment.getBody()).isEqualTo("Original");
    }

    @Test
    void deleteComment_memberCannotDeleteSomeoneElses() {
        assertForbidden(this::delete);
        assertThat(comment.getDeletedAt()).isNull();
    }

    @Test
    void deleteComment_memberDeletesOwnSoftly() {
        comment.getAuthor().setId(10L);

        delete();

        assertThat(comment.getDeletedAt()).isNotNull();
    }

    @Test
    void deleteComment_adminDeletesAnyone() {
        member.setRoleName(WorkspaceRole.ADMIN);

        delete();

        assertThat(comment.getDeletedAt()).isNotNull();
    }
}
