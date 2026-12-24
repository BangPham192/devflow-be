package com.backend.devflow.repository;

import com.backend.devflow.models.IssueComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface IssueCommentRepository extends JpaRepository<IssueComment, Long> {
    @EntityGraph(attributePaths = "author")
    Page<IssueComment> findAllByIssueIdAndDeletedAtIsNull(Long issueId, Pageable pageable);

    @EntityGraph(attributePaths = "author")
    Optional<IssueComment> findByPublicIdAndIssueIdAndDeletedAtIsNull(UUID publicId, Long issueId);
}
