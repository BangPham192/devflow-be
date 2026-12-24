package com.backend.devflow.repository;

import com.backend.devflow.models.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against the configured MySQL database; every test is rolled back. */
@SpringBootTest
@Transactional
class WorkspaceRepositoryTest {

    @Autowired
    private WorkspaceRepository workspaceRepository;
    @Autowired
    private WorkspaceMemberRepository workspaceMemberRepository;
    @Autowired
    private UserRepository userRepository;

    private User alice;
    private User bob;
    private User carol;
    private Workspace w1;
    private Workspace w2;
    private Workspace w3;

    @BeforeEach
    void setUp() {
        alice = saveUser();
        bob = saveUser();
        carol = saveUser();

        w1 = saveWorkspace("w1", alice);
        w2 = saveWorkspace("w2", bob);
        w3 = saveWorkspace("w3", bob);

        join(w1, alice, WorkspaceRole.OWNER);
        join(w2, bob, WorkspaceRole.OWNER);
        join(w3, bob, WorkspaceRole.OWNER);
        join(w2, alice, WorkspaceRole.VIEWER);
        join(w3, alice, WorkspaceRole.MEMBER);
    }

    private User saveUser() {
        User user = new User();
        user.setPublicId(UUID.randomUUID());
        user.setUsername("test-" + user.getPublicId());
        user.setEmail(user.getPublicId() + "@test.invalid");
        user.setPasswordHash("x");
        user.setStatus(UserStatus.values()[0]);
        return userRepository.save(user);
    }

    private Workspace saveWorkspace(String name, User owner) {
        Workspace workspace = new Workspace();
        workspace.setPublicId(UUID.randomUUID());
        workspace.setName(name);
        workspace.setOwner(owner);
        workspace.setStatus(WorkspaceStatus.OPEN);
        return workspaceRepository.save(workspace);
    }

    private void join(Workspace workspace, User user, WorkspaceRole role) {
        WorkspaceMember member = new WorkspaceMember();
        member.setWorkspace(workspace);
        member.setUser(user);
        member.setRoleName(role);
        workspaceMemberRepository.save(member);
    }

    private List<String> namesFor(User user) {
        return workspaceRepository.findAllByMemberEmail(user.getEmail(), PageRequest.of(0, 20))
                .map(Workspace::getName)
                .getContent();
    }

    @Test
    void findAllByMemberEmail_returnsOnlyWorkspacesTheUserBelongsTo() {
        assertThat(namesFor(bob)).containsExactlyInAnyOrder("w2", "w3");
    }

    @Test
    void findAllByMemberEmail_includesWorkspacesJoinedWithAnyRole() {
        assertThat(namesFor(alice)).containsExactlyInAnyOrder("w1", "w2", "w3");
    }

    @Test
    void findAllByMemberEmail_returnsNothingForUserWithoutMembership() {
        assertThat(namesFor(carol)).isEmpty();
    }

    @Test
    void findAllByMemberEmail_countsEachWorkspaceOnce() {
        var page = workspaceRepository.findAllByMemberEmail(alice.getEmail(), PageRequest.of(0, 2));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).hasSize(2);
    }
}
