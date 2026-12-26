package com.backend.devflow.dtos;

import com.backend.devflow.models.WorkspaceRole;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record DashboardDto(Summary summary,
                           List<DailyCount> completedPerDay,
                           List<MemberLoad> members,
                           List<ProjectProgress> projects) {

    public record Summary(long totalIssues, long doneIssues, long completionRate,
                          long doneThisWeek, long doneLastWeek, double weekOverWeekPercent) {
    }

    public record DailyCount(LocalDate date, long count) {
    }

    public record MemberLoad(UUID userId, String name, WorkspaceRole role, long openIssues, long doneIssues) {
    }

    public record ProjectProgress(UUID projectId, String name, long total, long done, long percent) {}

}
