package com.backend.devflow.services;

import com.backend.devflow.dtos.AssigneeStatusCount;
import com.backend.devflow.dtos.DashboardDto;
import com.backend.devflow.dtos.ProjectStatusCount;
import com.backend.devflow.models.*;
import com.backend.devflow.repository.IssueRepository;
import com.backend.devflow.repository.ProjectRepository;
import com.backend.devflow.repository.WorkspaceMemberRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static java.util.stream.Collectors.*;

@Service
public class DashboardService {
    private final WorkspaceAccessPolicy workspaceAccessPolicy;
    private final ProjectRepository projectRepository;
    private final IssueRepository issueRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private static final int DAYS = 7;

    @Autowired
    public DashboardService(WorkspaceAccessPolicy workspaceAccessPolicy,
                            ProjectRepository projectRepository,
                            IssueRepository issueRepository,
                            WorkspaceMemberRepository workspaceMemberRepository) {
        this.workspaceAccessPolicy = workspaceAccessPolicy;
        this.projectRepository = projectRepository;
        this.issueRepository = issueRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
    }

    @Transactional(readOnly = true)
    public DashboardDto getDashboard(UUID workspaceId, UserDetails currentUser) {
        WorkspaceMember caller = workspaceAccessPolicy.require(workspaceId, currentUser, List.of());
        return build(caller.getWorkspaceId(), LocalDate.now());
    }

    public DashboardDto build(Long workspaceId, LocalDate now) {
        List<Project> projects = projectRepository.findAllByWorkspaceId(workspaceId)
            .stream()
            .filter(p -> p.getStatus() == ProjectStatus.ACTIVE)
            .toList();
        List<Long> projectIds = projects.stream().map(BaseEntity::getId).toList();
        List<ProjectStatusCount> byProject = projectIds.isEmpty() ? List.of() : issueRepository.countByProjectAndStatus(projectIds);
        List<AssigneeStatusCount> byAssignee = projectIds.isEmpty() ? List.of() : issueRepository.countByAssigneeAndStatus(projectIds);
        List<DashboardDto.DailyCount> daily = completedPerDay(projectIds, now);
        return new DashboardDto(
            summary(byProject, daily),
            daily,
            members(workspaceId, byAssignee),
            progress(projects, byProject));
    }

    private List<DashboardDto.ProjectProgress> progress(List<Project> projects, List<ProjectStatusCount> rows) {
        Map<Long, Long> total = rows.stream().collect(
                groupingBy(ProjectStatusCount::projectId, summingLong(ProjectStatusCount::issueCount)));
        Map<Long, Long> done = rows.stream().filter(r -> r.status() == IssueStatus.DONE).collect(
                toMap(ProjectStatusCount::projectId, ProjectStatusCount::issueCount));

        return projects.stream().map(p -> {
            long t = total.getOrDefault(p.getId(), 0L);
            long d = done.getOrDefault(p.getId(), 0L);
            return new DashboardDto.ProjectProgress(p.getPublicId(), p.getName(), t, d, percent(d, t));
        }).toList();
    }

    private static long percent(long part, long whole) {
        return whole == 0 ? 0 : Math.round(part * 100.0 / whole);
    }

    private List<DashboardDto.MemberLoad> members(Long workspaceId, List<AssigneeStatusCount> byAssignee) {
        Map<Long, Long> done = new HashMap<>();
        Map<Long, Long> open = new HashMap<>();
        for (var o : byAssignee) {
            (o.status() == IssueStatus.DONE ? done : open).merge(o.userId(), o.issueCount(), Long::sum);
        }
        return workspaceMemberRepository.findByWorkspaceId(workspaceId).stream()
            .map(m -> new DashboardDto.MemberLoad(m.getUser().getPublicId(), m.getUser().getUsername(), m.getRoleName(),
                open.getOrDefault(m.getUserId(), 0L), done.getOrDefault(m.getUserId(), 0L)))
            .sorted(Comparator.comparingLong(DashboardDto.MemberLoad::openIssues).reversed())
            .collect(toList());
    }

    private DashboardDto.Summary summary(List<ProjectStatusCount> byProject, List<DashboardDto.DailyCount> daily) {
        long total = byProject.stream().mapToLong(ProjectStatusCount::issueCount).sum();
        long done  = byProject.stream().filter(r -> r.status() == IssueStatus.DONE)
                    .mapToLong(ProjectStatusCount::issueCount).sum();
        long lastWeek = daily.subList(0, DAYS).stream().mapToLong(DashboardDto.DailyCount::count).sum();
        long thisWeek = daily.subList(DAYS, 2 * DAYS).stream().mapToLong(DashboardDto.DailyCount::count).sum();
        double change = lastWeek == 0 ? 0 : Math.round((thisWeek - lastWeek) * 1000.0 / lastWeek) / 10.0;
        return new DashboardDto.Summary(total, done, percent(done, total), thisWeek, lastWeek, change);
    }

    private List<DashboardDto.DailyCount> completedPerDay(List<Long> projectIds, LocalDate now) {
        LocalDate from = now.minusDays(2L * DAYS - 1);
        Map<LocalDate, Long> perDay = projectIds.isEmpty() ? Map.of()
            : issueRepository.findDoneAtSince(projectIds, from.atStartOfDay()).stream()
              .collect(groupingBy(LocalDateTime::toLocalDate, counting()));
        return from.datesUntil(now.plusDays(1))
                .map(d -> new DashboardDto.DailyCount(d, perDay.getOrDefault(d, 0L))).collect(toList());
    }
}
