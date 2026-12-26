package com.backend.devflow.repository;

import com.backend.devflow.models.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against the configured MySQL database; every test is rolled back. */
@SpringBootTest
@Transactional
class IssueRepositoryTest {

    /** No project has this id, so existing rows cannot interfere. */
    private static final long PROJECT_ID = -1L;

    @Autowired
    private IssueRepository issueRepository;
    @Autowired
    private UserRepository userRepository;

    private User alice;

    @BeforeEach
    void setUp() {
        alice = new User();
        alice.setPublicId(UUID.randomUUID());
        alice.setUsername("test-" + alice.getPublicId());
        alice.setEmail(alice.getPublicId() + "@test.invalid");
        alice.setPasswordHash("x");
        alice.setStatus(UserStatus.values()[0]);
        userRepository.save(alice);

        save("unassigned todo", IssueStatus.TODO, null, false);
        save("alice todo", IssueStatus.TODO, alice, false);
        save("alice done", IssueStatus.DONE, alice, false);
        save("deleted", IssueStatus.TODO, alice, true);
    }

    private void save(String title, IssueStatus status, User assignee, boolean deleted) {
        Issue issue = new Issue();
        issue.setPublicId(UUID.randomUUID());
        issue.setProjectId(PROJECT_ID);
        issue.setTitle(title);
        issue.setType(IssueType.TASK);
        issue.setPriority(IssuePriority.LOW);
        issue.setStatus(status);
        issue.setReporter(alice);
        issue.setAssignee(assignee);
        issue.setDeletedAt(deleted ? LocalDateTime.now() : null);
        issueRepository.save(issue);
    }

    private static final PageRequest PAGE = PageRequest.of(0, 20);

    private java.util.List<String> titles(org.springframework.data.domain.Page<Issue> page) {
        return page.map(Issue::getTitle).getContent();
    }

    @Test
    void findAllByProject_includesUnassignedAndSkipsDeleted() {
        assertThat(titles(issueRepository.findAllByProjectIdAndDeletedAtIsNull(PROJECT_ID, PAGE)))
                .containsExactlyInAnyOrder("unassigned todo", "alice todo", "alice done");
    }

    @Test
    void filters_applyStatusAndAssignee() {
        assertThat(titles(issueRepository.findAllByProjectIdAndStatusAndDeletedAtIsNull(
                PROJECT_ID, IssueStatus.TODO, PAGE)))
                .containsExactlyInAnyOrder("unassigned todo", "alice todo");
        assertThat(titles(issueRepository.findAllByProjectIdAndAssigneePublicIdAndDeletedAtIsNull(
                PROJECT_ID, alice.getPublicId(), PAGE)))
                .containsExactlyInAnyOrder("alice todo", "alice done");
        assertThat(titles(issueRepository.findAllByProjectIdAndStatusAndAssigneePublicIdAndDeletedAtIsNull(
                PROJECT_ID, IssueStatus.DONE, alice.getPublicId(), PAGE)))
                .containsExactly("alice done");
        assertThat(titles(issueRepository.findAllByProjectIdAndAssigneePublicIdAndDeletedAtIsNull(
                PROJECT_ID, UUID.randomUUID(), PAGE))).isEmpty();
    }

    @Test
    void findAllByAssigneeIdAndProjectIdIn_includesSoftDeletedIssues() {
        assertThat(issueRepository.findAllByAssigneeIdAndProjectIdIn(alice.getId(), java.util.List.of(PROJECT_ID)))
                .extracting(Issue::getTitle)
                .containsExactlyInAnyOrder("alice todo", "alice done", "deleted");
    }

    @Test
    void countByProjectAndStatus_groupsAndSkipsDeleted() {
        var rows = issueRepository.countByProjectAndStatus(java.util.List.of(PROJECT_ID));

        assertThat(rows).extracting(r -> r.status() + ":" + r.issueCount())
                .containsExactlyInAnyOrder("TODO:2", "DONE:1");
        assertThat(rows).allSatisfy(r -> assertThat(r.projectId()).isEqualTo(PROJECT_ID));
    }

    @Test
    void countByAssigneeAndStatus_ignoresUnassignedAndDeleted() {
        var rows = issueRepository.countByAssigneeAndStatus(java.util.List.of(PROJECT_ID));

        assertThat(rows).extracting(r -> r.userId() + ":" + r.status() + ":" + r.issueCount())
                .containsExactlyInAnyOrder(alice.getId() + ":TODO:1", alice.getId() + ":DONE:1");
    }

    @Test
    void findDoneAtSince_returnsOnlyRecentNonDeletedDoneDates() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        saveDone("recent", now.minusDays(1), false);
        saveDone("old", now.minusDays(30), false);
        saveDone("recent but deleted", now.minusDays(1), true);

        var result = issueRepository.findDoneAtSince(java.util.List.of(PROJECT_ID), now.minusDays(14));

        assertThat(result).containsExactly(now.minusDays(1));
    }

    private void saveDone(String title, LocalDateTime doneAt, boolean deleted) {
        Issue issue = new Issue();
        issue.setPublicId(UUID.randomUUID());
        issue.setProjectId(PROJECT_ID);
        issue.setTitle(title);
        issue.setType(IssueType.TASK);
        issue.setPriority(IssuePriority.LOW);
        issue.setStatus(IssueStatus.DONE);
        issue.setReporter(alice);
        issue.setDoneAt(doneAt);
        issue.setDeletedAt(deleted ? LocalDateTime.now() : null);
        issueRepository.save(issue);
    }
}
