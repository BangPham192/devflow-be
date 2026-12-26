package com.backend.devflow.services;

import com.backend.devflow.exception.BaseException;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.mapper.IssueMapper;
import com.backend.devflow.models.*;
import com.backend.devflow.repository.IssueRepository;
import com.backend.devflow.repository.ProjectRepository;
import com.backend.devflow.repository.UserRepository;
import com.backend.devflow.repository.WorkspaceMemberRepository;
import com.backend.devflow.request.IssueAssigneeRequest;
import com.backend.devflow.request.IssueCreateRequest;
import com.backend.devflow.request.IssueStatusRequest;
import com.backend.devflow.request.IssueUpdateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueServiceTest {

    @Mock
    private IssueRepository issueRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private WorkspaceAccessPolicy workspaceAccessPolicy;
    @Spy
    private IssueMapper issueMapper = Mappers.getMapper(IssueMapper.class);
    @Mock
    private UserDetails currentUser;
    @Mock
    private UserRepository userRepository;
    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    @InjectMocks
    private IssueService issueService;

    private final UUID workspaceId = UUID.randomUUID();
    private final UUID projectId = UUID.randomUUID();
    private final IssueCreateRequest request =
            new IssueCreateRequest("  Fix login  ", null, IssueType.BUG, IssuePriority.HIGH);
    private WorkspaceMember member;
    private Project project;

    @BeforeEach
    void setUp() {
        Workspace workspace = new Workspace();
        workspace.setId(1L);
        member = new WorkspaceMember();
        member.setWorkspace(workspace);
        member.setUser(new User());
        member.setRoleName(WorkspaceRole.MEMBER);
        project = new Project();
        project.setId(5L);
        project.setWorkspaceId(1L);
        project.setStatus(ProjectStatus.ACTIVE);

        lenient().when(workspaceAccessPolicy.require(workspaceId, currentUser, List.of())).thenReturn(member);
    }

    private void projectExists() {
        when(projectRepository.findByPublicId(projectId)).thenReturn(Optional.of(project));
    }

    private void assertCreateFailsWith(HttpStatus status) {
        assertThatThrownBy(() -> issueService.createIssue(workspaceId, projectId, request, currentUser))
                .isInstanceOfSatisfying(BaseException.class, e -> assertThat(e.getStatus()).isEqualTo(status));
        verify(issueRepository, never()).save(any());
    }

    @Test
    void createIssue_byMember_startsAsTodoReportedByCaller() {
        projectExists();

        issueService.createIssue(workspaceId, projectId, request, currentUser);

        ArgumentCaptor<Issue> saved = ArgumentCaptor.forClass(Issue.class);
        verify(issueRepository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(IssueStatus.TODO);
        assertThat(saved.getValue().getReporter()).isSameAs(member.getUser());
        assertThat(saved.getValue().getProjectId()).isEqualTo(5L);
        assertThat(saved.getValue().getTitle()).isEqualTo("Fix login");
        assertThat(saved.getValue().getType()).isEqualTo(IssueType.BUG);
        assertThat(saved.getValue().getPriority()).isEqualTo(IssuePriority.HIGH);
        assertThat(saved.getValue().getPublicId()).isNotNull();
    }

    @Test
    void createIssue_byViewer_isForbidden() {
        member.setRoleName(WorkspaceRole.VIEWER);

        assertCreateFailsWith(HttpStatus.FORBIDDEN);
    }

    @Test
    void createIssue_inArchivedProject_isConflict() {
        projectExists();
        project.setStatus(ProjectStatus.ARCHIVED);

        assertCreateFailsWith(HttpStatus.CONFLICT);
    }

    @Test
    void createIssue_inAnotherWorkspacesProject_isNotFound() {
        projectExists();
        project.setWorkspaceId(2L);

        assertCreateFailsWith(HttpStatus.NOT_FOUND);
    }

    @Test
    void getIssue_fromAnotherProject_isNotFound() {
        projectExists();
        UUID issueId = UUID.randomUUID();
        when(issueRepository.findByPublicIdAndProjectIdAndDeletedAtIsNull(issueId, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> issueService.getIssue(workspaceId, projectId, issueId, currentUser))
                .isInstanceOfSatisfying(BaseException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    private final UUID issueId = UUID.randomUUID();

    private Issue existingIssue(long reporterUserId) {
        projectExists();
        member.getUser().setId(10L);
        User reporter = new User();
        reporter.setId(reporterUserId);
        Issue issue = new Issue();
        issue.setTitle("Old title");
        issue.setDescription("Keep me");
        issue.setVersion(3L);
        issue.setReporter(reporter);
        when(issueRepository.findByPublicIdAndProjectIdAndDeletedAtIsNull(issueId, 5L))
                .thenReturn(Optional.of(issue));
        return issue;
    }

    private static void assertFailsWith(HttpStatus status, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(BaseException.class, e -> assertThat(e.getStatus()).isEqualTo(status));
    }

    @Test
    void updateIssue_changesOnlyTheProvidedFields() {
        Issue issue = existingIssue(10L);
        when(issueRepository.saveAndFlush(issue)).thenReturn(issue);

        issueService.updateIssue(workspaceId, projectId, issueId,
                new IssueUpdateRequest(3L, " New title ", null, null, null), currentUser);

        assertThat(issue.getTitle()).isEqualTo("New title");
        assertThat(issue.getDescription()).isEqualTo("Keep me");
        assertThat(issue.getVersion()).isEqualTo(3L);
    }

    @Test
    void updateIssue_withStaleVersion_isConflict() {
        Issue issue = existingIssue(10L);

        assertFailsWith(HttpStatus.CONFLICT, () -> issueService.updateIssue(workspaceId, projectId, issueId,
                new IssueUpdateRequest(2L, "New title", null, null, null), currentUser));
        assertThat(issue.getTitle()).isEqualTo("Old title");
    }

    @Test
    void assign_toSomeoneOutsideTheWorkspace_isRejected() {
        existingIssue(10L);
        User outsider = new User();
        outsider.setId(99L);
        UUID outsiderId = UUID.randomUUID();
        when(userRepository.findByPublicId(outsiderId)).thenReturn(Optional.of(outsider));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(1L, 99L)).thenReturn(Optional.empty());

        assertFailsWith(HttpStatus.BAD_REQUEST, () -> issueService.assign(workspaceId, projectId, issueId,
                new IssueAssigneeRequest(outsiderId), currentUser));
        verify(issueRepository, never()).saveAndFlush(any());
    }

    @Test
    void deleteIssue_memberCannotDeleteSomeoneElsesIssue() {
        Issue issue = existingIssue(11L);

        assertFailsWith(HttpStatus.FORBIDDEN,
                () -> issueService.deleteIssue(workspaceId, projectId, issueId, currentUser));
        assertThat(issue.getDeletedAt()).isNull();
    }

    @Test
    void deleteIssue_memberDeletesOwnIssueSoftly() {
        Issue issue = existingIssue(10L);

        issueService.deleteIssue(workspaceId, projectId, issueId, currentUser);

        assertThat(issue.getDeletedAt()).isNotNull();
        verify(issueRepository, never()).delete(any());
    }

    @Test
    void listIssues_capsThePageSize() {
        projectExists();
        when(issueRepository.findAllByProjectIdAndDeletedAtIsNull(eq(5L), any())).thenReturn(Page.empty());
        PageRequestCustom page = new PageRequestCustom();
        page.setPageSize(1000);

        issueService.listIssues(workspaceId, projectId, null, null, page, currentUser);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(issueRepository).findAllByProjectIdAndDeletedAtIsNull(eq(5L), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void listIssues_picksTheQueryMatchingTheFilters() {
        projectExists();
        UUID assignee = UUID.randomUUID();
        when(issueRepository.findAllByProjectIdAndStatusAndDeletedAtIsNull(eq(5L), eq(IssueStatus.DONE), any()))
                .thenReturn(Page.empty());
        when(issueRepository.findAllByProjectIdAndAssigneePublicIdAndDeletedAtIsNull(eq(5L), eq(assignee), any()))
                .thenReturn(Page.empty());
        when(issueRepository.findAllByProjectIdAndStatusAndAssigneePublicIdAndDeletedAtIsNull(
                eq(5L), eq(IssueStatus.TODO), eq(assignee), any())).thenReturn(Page.empty());
        PageRequestCustom page = new PageRequestCustom();

        issueService.listIssues(workspaceId, projectId, IssueStatus.DONE, null, page, currentUser);
        issueService.listIssues(workspaceId, projectId, null, assignee, page, currentUser);
        issueService.listIssues(workspaceId, projectId, IssueStatus.TODO, assignee, page, currentUser);

        verify(issueRepository).findAllByProjectIdAndStatusAndDeletedAtIsNull(eq(5L), eq(IssueStatus.DONE), any());
        verify(issueRepository).findAllByProjectIdAndAssigneePublicIdAndDeletedAtIsNull(eq(5L), eq(assignee), any());
        verify(issueRepository).findAllByProjectIdAndStatusAndAssigneePublicIdAndDeletedAtIsNull(
                eq(5L), eq(IssueStatus.TODO), eq(assignee), any());
    }

    @Test
    void unassignInWorkspace_clearsTheAssigneeOnTheUsersIssuesInThatWorkspace() {
        Issue mine = new Issue();
        mine.setAssignee(new User());
        when(projectRepository.findAllByWorkspaceId(3L)).thenReturn(List.of(project));
        when(issueRepository.findAllByAssigneeIdAndProjectIdIn(10L, List.of(5L))).thenReturn(List.of(mine));

        issueService.unassignInWorkspace(3L, 10L);

        assertThat(mine.getAssignee()).isNull();
    }

    @Test
    void unassignInWorkspace_withoutProjectsDoesNotQueryIssues() {
        when(projectRepository.findAllByWorkspaceId(3L)).thenReturn(List.of());

        issueService.unassignInWorkspace(3L, 10L);

        verify(issueRepository, never()).findAllByAssigneeIdAndProjectIdIn(any(), any());
    }

    private void changeStatus(Issue issue, IssueStatus status) {
        when(issueRepository.saveAndFlush(issue)).thenReturn(issue);
        issueService.changeStatus(workspaceId, projectId, issueId, new IssueStatusRequest(status), currentUser);
    }

    @Test
    void changeStatus_toDone_recordsWhenItWasCompleted() {
        Issue issue = existingIssue(10L);
        issue.setStatus(IssueStatus.IN_REVIEW);
        LocalDateTime before = LocalDateTime.now();

        changeStatus(issue, IssueStatus.DONE);

        assertThat(issue.getStatus()).isEqualTo(IssueStatus.DONE);
        assertThat(issue.getDoneAt()).isBetween(before, LocalDateTime.now());
    }

    @Test
    void changeStatus_toDoneAgain_keepsTheOriginalCompletionTime() {
        Issue issue = existingIssue(10L);
        LocalDateTime completedEarlier = LocalDateTime.now().minusDays(3);
        issue.setStatus(IssueStatus.DONE);
        issue.setDoneAt(completedEarlier);

        changeStatus(issue, IssueStatus.DONE);

        assertThat(issue.getDoneAt()).isEqualTo(completedEarlier);
    }

    @Test
    void changeStatus_awayFromDone_clearsTheCompletionTime() {
        Issue issue = existingIssue(10L);
        issue.setStatus(IssueStatus.DONE);
        issue.setDoneAt(LocalDateTime.now().minusDays(1));

        changeStatus(issue, IssueStatus.IN_PROGRESS);

        assertThat(issue.getStatus()).isEqualTo(IssueStatus.IN_PROGRESS);
        assertThat(issue.getDoneAt()).isNull();
    }

    @Test
    void changeStatus_betweenOpenStatuses_leavesNoCompletionTime() {
        Issue issue = existingIssue(10L);
        issue.setStatus(IssueStatus.TODO);

        changeStatus(issue, IssueStatus.IN_PROGRESS);

        assertThat(issue.getDoneAt()).isNull();
    }
}
