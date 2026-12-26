package com.backend.devflow.services;

import com.backend.devflow.dtos.AssigneeStatusCount;
import com.backend.devflow.dtos.DashboardDto;
import com.backend.devflow.dtos.ProjectStatusCount;
import com.backend.devflow.models.*;
import com.backend.devflow.repository.IssueRepository;
import com.backend.devflow.repository.ProjectRepository;
import com.backend.devflow.repository.WorkspaceMemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);
    private static final long WORKSPACE_ID = 1L;

    @Mock
    private WorkspaceAccessPolicy workspaceAccessPolicy;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private IssueRepository issueRepository;
    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock
    private UserDetails currentUser;

    @InjectMocks
    private DashboardService dashboardService;

    private Project project(long id, String name, ProjectStatus status) {
        Project project = new Project();
        project.setId(id);
        project.setPublicId(UUID.randomUUID());
        project.setName(name);
        project.setStatus(status);
        project.setWorkspaceId(WORKSPACE_ID);
        return project;
    }

    private WorkspaceMember member(long userId, String username, WorkspaceRole role) {
        User user = new User();
        user.setId(userId);
        user.setPublicId(UUID.randomUUID());
        user.setUsername(username);
        WorkspaceMember member = new WorkspaceMember();
        member.setUser(user);
        member.setUserId(userId);
        member.setRoleName(role);
        return member;
    }

    private void activeProject(Project... projects) {
        when(projectRepository.findAllByWorkspaceId(WORKSPACE_ID)).thenReturn(List.of(projects));
    }

    // ---- access ----

    @Test
    void getDashboard_forNonMember_failsBeforeReadingAnyData() {
        UUID workspaceId = UUID.randomUUID();
        when(workspaceAccessPolicy.require(workspaceId, currentUser, List.of()))
                .thenThrow(new IllegalStateException("not a member"));

        assertThatThrownBy(() -> dashboardService.getDashboard(workspaceId, currentUser))
                .isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(projectRepository, issueRepository, workspaceMemberRepository);
    }

    @Test
    void getDashboard_readsTheWorkspaceOfTheAuthorisedMember() {
        UUID workspaceId = UUID.randomUUID();
        WorkspaceMember caller = member(10L, "alice", WorkspaceRole.VIEWER);
        caller.setWorkspaceId(WORKSPACE_ID);
        when(workspaceAccessPolicy.require(workspaceId, currentUser, List.of())).thenReturn(caller);
        activeProject(project(5L, "Core", ProjectStatus.ACTIVE));

        DashboardDto dashboard = dashboardService.getDashboard(workspaceId, currentUser);

        assertThat(dashboard.projects()).extracting(DashboardDto.ProjectProgress::name).containsExactly("Core");
        verify(workspaceMemberRepository).findByWorkspaceId(WORKSPACE_ID);
    }

    // ---- no (active) projects ----

    @Test
    void build_withoutActiveProjects_skipsAggregateQueriesAndReturnsZeros() {
        activeProject(project(6L, "Old", ProjectStatus.ARCHIVED));
        when(workspaceMemberRepository.findByWorkspaceId(WORKSPACE_ID))
                .thenReturn(List.of(member(10L, "alice", WorkspaceRole.OWNER)));

        DashboardDto dashboard = dashboardService.build(WORKSPACE_ID, TODAY);

        verifyNoInteractions(issueRepository);
        assertThat(dashboard.projects()).isEmpty();
        assertThat(dashboard.summary().totalIssues()).isZero();
        assertThat(dashboard.summary().completionRate()).isZero();
        assertThat(dashboard.completedPerDay()).hasSize(14).allMatch(d -> d.count() == 0);
        assertThat(dashboard.members()).extracting(DashboardDto.MemberLoad::name).containsExactly("alice");
    }

    @Test
    void build_ignoresArchivedProjects() {
        activeProject(project(5L, "Core", ProjectStatus.ACTIVE), project(6L, "Old", ProjectStatus.ARCHIVED));

        DashboardDto dashboard = dashboardService.build(WORKSPACE_ID, TODAY);

        assertThat(dashboard.projects()).extracting(DashboardDto.ProjectProgress::name).containsExactly("Core");
        verify(issueRepository).countByProjectAndStatus(List.of(5L));
        verify(issueRepository).countByAssigneeAndStatus(List.of(5L));
    }

    // ---- summary and progress ----

    @Test
    void build_computesPerProjectProgressAndOverallSummary() {
        activeProject(project(5L, "Core", ProjectStatus.ACTIVE), project(7L, "Empty", ProjectStatus.ACTIVE));
        when(issueRepository.countByProjectAndStatus(List.of(5L, 7L))).thenReturn(List.of(
                new ProjectStatusCount(5L, IssueStatus.TODO, 2),
                new ProjectStatusCount(5L, IssueStatus.IN_PROGRESS, 1),
                new ProjectStatusCount(5L, IssueStatus.DONE, 1)));

        DashboardDto dashboard = dashboardService.build(WORKSPACE_ID, TODAY);

        assertThat(dashboard.projects()).extracting(
                        DashboardDto.ProjectProgress::name, DashboardDto.ProjectProgress::total,
                        DashboardDto.ProjectProgress::done, DashboardDto.ProjectProgress::percent)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Core", 4L, 1L, 25L),
                        org.assertj.core.groups.Tuple.tuple("Empty", 0L, 0L, 0L));
        assertThat(dashboard.summary().totalIssues()).isEqualTo(4);
        assertThat(dashboard.summary().doneIssues()).isEqualTo(1);
        assertThat(dashboard.summary().completionRate()).isEqualTo(25);
    }

    // ---- completed per day ----

    @Test
    void build_alwaysReturnsFourteenConsecutiveDaysEndingToday() {
        activeProject(project(5L, "Core", ProjectStatus.ACTIVE));

        DashboardDto dashboard = dashboardService.build(WORKSPACE_ID, TODAY);

        List<LocalDate> days = dashboard.completedPerDay().stream().map(DashboardDto.DailyCount::date).toList();
        assertThat(days).hasSize(14);
        assertThat(days.get(0)).isEqualTo(TODAY.minusDays(13));
        assertThat(days.get(13)).isEqualTo(TODAY);
        assertThat(dashboard.completedPerDay()).allMatch(d -> d.count() == 0);
    }

    @Test
    void build_asksForIssuesDoneSinceTheStartOfTheFirstDay() {
        activeProject(project(5L, "Core", ProjectStatus.ACTIVE));

        dashboardService.build(WORKSPACE_ID, TODAY);

        ArgumentCaptor<LocalDateTime> since = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(issueRepository).findDoneAtSince(eq(List.of(5L)), since.capture());
        assertThat(since.getValue()).isEqualTo(TODAY.minusDays(13).atStartOfDay());
    }

    @Test
    void build_groupsDoneTimesByDayAndComparesWithLastWeek() {
        activeProject(project(5L, "Core", ProjectStatus.ACTIVE));
        when(issueRepository.findDoneAtSince(eq(List.of(5L)), any())).thenReturn(List.of(
                TODAY.atTime(9, 30),
                TODAY.atTime(23, 59),
                TODAY.minusDays(6).atTime(8, 0),   // oldest day of this week
                TODAY.minusDays(7).atTime(8, 0))); // newest day of last week

        DashboardDto dashboard = dashboardService.build(WORKSPACE_ID, TODAY);

        assertThat(dashboard.completedPerDay().get(13).count()).isEqualTo(2);
        assertThat(dashboard.summary().doneThisWeek()).isEqualTo(3);
        assertThat(dashboard.summary().doneLastWeek()).isEqualTo(1);
        assertThat(dashboard.summary().weekOverWeekPercent()).isEqualTo(200.0);
    }

    @Test
    void build_whenNothingWasDoneLastWeek_changeIsZeroInsteadOfDividingByZero() {
        activeProject(project(5L, "Core", ProjectStatus.ACTIVE));
        when(issueRepository.findDoneAtSince(eq(List.of(5L)), any()))
                .thenReturn(List.of(TODAY.atTime(10, 0)));

        DashboardDto dashboard = dashboardService.build(WORKSPACE_ID, TODAY);

        assertThat(dashboard.summary().doneLastWeek()).isZero();
        assertThat(dashboard.summary().doneThisWeek()).isEqualTo(1);
        assertThat(dashboard.summary().weekOverWeekPercent()).isZero();
    }

    @Test
    void build_reportsADropComparedWithLastWeek() {
        activeProject(project(5L, "Core", ProjectStatus.ACTIVE));
        when(issueRepository.findDoneAtSince(eq(List.of(5L)), any())).thenReturn(List.of(
                TODAY.atTime(10, 0),
                TODAY.minusDays(8).atTime(10, 0), TODAY.minusDays(9).atTime(10, 0),
                TODAY.minusDays(10).atTime(10, 0), TODAY.minusDays(11).atTime(10, 0)));

        DashboardDto dashboard = dashboardService.build(WORKSPACE_ID, TODAY);

        assertThat(dashboard.summary().weekOverWeekPercent()).isEqualTo(-75.0);
    }

    // ---- members ----

    @Test
    void build_listsEveryMemberWithOpenAndDoneCountsBusiestFirst() {
        activeProject(project(5L, "Core", ProjectStatus.ACTIVE));
        when(issueRepository.countByAssigneeAndStatus(List.of(5L))).thenReturn(List.of(
                new AssigneeStatusCount(10L, IssueStatus.TODO, 1),
                new AssigneeStatusCount(10L, IssueStatus.DONE, 4),
                new AssigneeStatusCount(11L, IssueStatus.TODO, 2),
                new AssigneeStatusCount(11L, IssueStatus.IN_REVIEW, 1)));
        when(workspaceMemberRepository.findByWorkspaceId(WORKSPACE_ID)).thenReturn(List.of(
                member(10L, "alice", WorkspaceRole.OWNER),
                member(12L, "carol", WorkspaceRole.VIEWER),
                member(11L, "bob", WorkspaceRole.MEMBER)));

        DashboardDto dashboard = dashboardService.build(WORKSPACE_ID, TODAY);

        assertThat(dashboard.members()).extracting(
                        DashboardDto.MemberLoad::name, DashboardDto.MemberLoad::role,
                        DashboardDto.MemberLoad::openIssues, DashboardDto.MemberLoad::doneIssues)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("bob", WorkspaceRole.MEMBER, 3L, 0L),
                        org.assertj.core.groups.Tuple.tuple("alice", WorkspaceRole.OWNER, 1L, 4L),
                        org.assertj.core.groups.Tuple.tuple("carol", WorkspaceRole.VIEWER, 0L, 0L));
    }
}
