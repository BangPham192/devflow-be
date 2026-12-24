package com.backend.devflow.models;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "issue_comments")
@Getter
@Setter
public class IssueComment extends BaseEntity {
    @Column(name = "public_id", unique = true, nullable = false, columnDefinition = "BINARY(16)")
    private UUID publicId;

    @Column(name = "issue_id", nullable = false)
    private Long issueId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id")
    private User author;

    @Column(name = "body", columnDefinition = "TEXT")
    private String body;

    /** Set on soft delete; deleted comments are never returned. */
    private LocalDateTime deletedAt;
}
