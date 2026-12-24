package com.backend.devflow.dtos;

import com.backend.devflow.models.IssuePriority;
import com.backend.devflow.models.IssueStatus;
import com.backend.devflow.models.IssueType;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class IssueDto {
    private UUID publicId;
    private String title;
    private String description;
    private IssueType type;
    private IssuePriority priority;
    private IssueStatus status;
    private UUID reporterId;
    private String reporterName;
    private UUID assigneeId;
    private String assigneeName;
    private Long version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
