package com.backend.devflow.dtos;

import com.backend.devflow.models.IssueStatus;

/** One row of the dashboard's "issues per assignee and status" aggregate. */
public record AssigneeStatusCount(Long userId, IssueStatus status, long issueCount) {
}
