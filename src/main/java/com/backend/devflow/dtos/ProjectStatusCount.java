package com.backend.devflow.dtos;

import com.backend.devflow.models.IssueStatus;

/** One row of the dashboard's "issues per project and status" aggregate. */
public record ProjectStatusCount(Long projectId, IssueStatus status, long issueCount) {
}
