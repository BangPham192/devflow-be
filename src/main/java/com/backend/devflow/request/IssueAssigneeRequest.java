package com.backend.devflow.request;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class IssueAssigneeRequest {
    /** Public id of a workspace member; null removes the assignee. */
    private UUID userId;
}
