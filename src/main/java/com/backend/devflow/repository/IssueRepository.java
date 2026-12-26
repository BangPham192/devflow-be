package com.backend.devflow.repository;

import com.backend.devflow.dtos.AssigneeStatusCount;
import com.backend.devflow.dtos.ProjectStatusCount;
import com.backend.devflow.models.Issue;
import com.backend.devflow.models.IssueStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Derived queries for listing (which one to call is decided by {@code IssueService}) plus the
 * aggregate queries behind the workspace dashboard.
 */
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

    // ---- dashboard aggregates: callers must not pass an empty projectIds ----

    @Query("""
            select new com.backend.devflow.dtos.ProjectStatusCount(i.projectId, i.status, count(i))
            from Issue i
            where i.projectId in :projectIds and i.deletedAt is null
            group by i.projectId, i.status
            """)
    List<ProjectStatusCount> countByProjectAndStatus(@Param("projectIds") Collection<Long> projectIds);

    @Query("""
            select new com.backend.devflow.dtos.AssigneeStatusCount(i.assignee.id, i.status, count(i))
            from Issue i
            where i.projectId in :projectIds and i.deletedAt is null and i.assignee is not null
            group by i.assignee.id, i.status
            """)
    List<AssigneeStatusCount> countByAssigneeAndStatus(@Param("projectIds") Collection<Long> projectIds);

    @Query("""
            select i.doneAt from Issue i
            where i.projectId in :projectIds and i.deletedAt is null and i.doneAt >= :since
            """)
    List<LocalDateTime> findDoneAtSince(@Param("projectIds") Collection<Long> projectIds,
                                        @Param("since") LocalDateTime since);
}
