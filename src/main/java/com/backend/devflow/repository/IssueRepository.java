package com.backend.devflow.repository;

import com.backend.devflow.models.Issue;
import com.backend.devflow.models.IssueStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Plain derived queries only; which one to call is decided by {@code IssueService}. */
@Repository
public interface IssueRepository extends JpaRepository<Issue, Long> {

    @EntityGraph(attributePaths = {"reporter", "assignee"})
    Page<Issue> findAllByProjectIdAndDeletedAtIsNull(Long projectId, Pageable pageable);

    @EntityGraph(attributePaths = {"reporter", "assignee"})
    Page<Issue> findAllByProjectIdAndStatusAndDeletedAtIsNull(Long projectId, IssueStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"reporter", "assignee"})
    Page<Issue> findAllByProjectIdAndAssigneePublicIdAndDeletedAtIsNull(Long projectId, UUID assigneePublicId, Pageable pageable);

    @EntityGraph(attributePaths = {"reporter", "assignee"})
    Page<Issue> findAllByProjectIdAndStatusAndAssigneePublicIdAndDeletedAtIsNull(Long projectId, IssueStatus status, UUID assigneePublicId, Pageable pageable);

    @EntityGraph(attributePaths = {"reporter", "assignee"})
    Optional<Issue> findByPublicIdAndProjectIdAndDeletedAtIsNull(UUID publicId, Long projectId);

    /** Includes soft-deleted issues: nobody should stay assigned once they leave. */
    List<Issue> findAllByAssigneeIdAndProjectIdIn(Long assigneeId, Collection<Long> projectIds);
}
