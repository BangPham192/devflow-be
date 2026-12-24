package com.backend.devflow.services;

import com.backend.devflow.ConfigReader;
import com.backend.devflow.dtos.WorkspaceInvitationDto;
import com.backend.devflow.exception.BaseException;
import com.backend.devflow.mapper.WorkspaceMapper;
import com.backend.devflow.models.User;
import com.backend.devflow.models.Workspace;
import com.backend.devflow.models.WorkspaceInvitation;
import com.backend.devflow.models.WorkspaceInvitationStatus;
import com.backend.devflow.models.WorkspaceMember;
import com.backend.devflow.models.WorkspaceRole;
import com.backend.devflow.repository.UserRepository;
import com.backend.devflow.repository.WorkspaceInvitationRepository;
import com.backend.devflow.repository.WorkspaceMemberRepository;
import com.backend.devflow.repository.WorkspaceRepository;
import com.backend.devflow.request.AcceptInvitationRequest;
import com.backend.devflow.request.InvitationCreateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class WorkspaceInvitationServiceTest {

    @Mock
    private WorkspaceRepository workspaceRepository;
    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private WorkspaceMapper workspaceMapper;
    @Mock
    private WorkspaceInvitationRepository invitationRepository;
    @Mock
    private WorkspaceAccessPolicy workspaceAccessPolicy;
    @Mock
    private UserDetails currentUser;
    @Mock
    private ConfigReader configReader;

    @InjectMocks
    private WorkspaceService workspaceService;

    private final UUID workspacePublicId = UUID.randomUUID();
    private User actor;
    private Workspace workspace;

    @BeforeEach
    void setUp() {
        actor = new User();
        actor.setId(10L);
        actor.setEmail("actor@example.com");

        workspace = new Workspace();
        workspace.setId(1L);

        lenient().when(currentUser.getUsername()).thenReturn("actor@example.com");
        lenient().when(userRepository.findByEmail("actor@example.com")).thenReturn(actor);
        lenient().when(workspaceRepository.findByPublicId(workspacePublicId)).thenReturn(Optional.of(workspace));
    }

    // ---------- helpers ----------

    private WorkspaceMember memberWithRole(WorkspaceRole role) {
        WorkspaceMember member = new WorkspaceMember();
        member.setRoleName(role);
        return member;
    }

    private void actorHasRole(WorkspaceRole role) {
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(1L, 10L))
                .thenReturn(Optional.of(memberWithRole(role)));
    }

    private InvitationCreateRequest inviteRequest(String email, WorkspaceRole role) {
        return new InvitationCreateRequest(email, role);
    }

    private static String sha256(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }

    private static HttpStatus statusOf(Throwable t) {
        return ((BaseException) t).getStatus();
    }

    // ---------- createInvitation ----------

    @Test
    void createInvitation_whenOwnerInvitesMember_savesPendingInvitationWithHashedToken() {
        actorHasRole(WorkspaceRole.OWNER);
        InvitationCreateRequest request = inviteRequest("bob@example.com", WorkspaceRole.MEMBER);
        WorkspaceInvitation entity = new WorkspaceInvitation();
        entity.setEmail("bob@example.com");
        WorkspaceInvitationDto dto = new WorkspaceInvitationDto();
        when(workspaceMapper.toEntity(request)).thenReturn(entity);
        when(workspaceMapper.toDto(entity)).thenReturn(dto);

        WorkspaceInvitationDto result = workspaceService.createInvitation(workspacePublicId, request, currentUser);

        assertThat(result).isSameAs(dto);
        ArgumentCaptor<WorkspaceInvitation> saved = ArgumentCaptor.forClass(WorkspaceInvitation.class);
        verify(invitationRepository).save(saved.capture());
        WorkspaceInvitation invitation = saved.getValue();
        assertThat(invitation.getStatus()).isEqualTo(WorkspaceInvitationStatus.PENDING);
        assertThat(invitation.getInviter()).isSameAs(actor);
        assertThat(invitation.getWorkspace()).isSameAs(workspace);
        assertThat(invitation.getExpiresAt()).isAfter(LocalDateTime.now().plusDays(6));
        assertThat(invitation.getTokenHash()).matches("[0-9a-f]{64}");
    }

    @Test
    void createInvitation_whenLinkLoggingEnabled_logsLinkWithTheTokenThatWasHashed(CapturedOutput output) throws Exception {
        actorHasRole(WorkspaceRole.OWNER);
        InvitationCreateRequest request = inviteRequest("bob@example.com", WorkspaceRole.MEMBER);
        WorkspaceInvitation entity = new WorkspaceInvitation();
        when(workspaceMapper.toEntity(request)).thenReturn(entity);
        when(configReader.isLogInvitationLink()).thenReturn(true);
        when(configReader.getFrontendUrl()).thenReturn("http://app.test");

        workspaceService.createInvitation(workspacePublicId, request, currentUser);

        Matcher link = Pattern.compile("http://app\\.test/invitations/accept#token=([A-Za-z0-9_-]+)")
                .matcher(output.getOut());
        assertThat(link.find()).isTrue();
        assertThat(sha256(link.group(1))).isEqualTo(entity.getTokenHash());
    }

    @Test
    void createInvitation_whenLinkLoggingDisabled_doesNotLogTheLink(CapturedOutput output) {
        actorHasRole(WorkspaceRole.OWNER);
        InvitationCreateRequest request = inviteRequest("bob@example.com", WorkspaceRole.MEMBER);
        when(workspaceMapper.toEntity(request)).thenReturn(new WorkspaceInvitation());

        workspaceService.createInvitation(workspacePublicId, request, currentUser);

        assertThat(output.getOut()).doesNotContain("/invitations/accept");
    }

    @Test
    void createInvitation_normalizesEmailBeforeSaving() {
        actorHasRole(WorkspaceRole.OWNER);
        InvitationCreateRequest request = inviteRequest("  Bob@Example.COM ", WorkspaceRole.MEMBER);
        WorkspaceInvitation entity = new WorkspaceInvitation();
        entity.setEmail("  Bob@Example.COM ");
        when(workspaceMapper.toEntity(request)).thenReturn(entity);

        workspaceService.createInvitation(workspacePublicId, request, currentUser);

        ArgumentCaptor<WorkspaceInvitation> saved = ArgumentCaptor.forClass(WorkspaceInvitation.class);
        verify(invitationRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("bob@example.com");
    }

    @Test
    void createInvitation_whenAdminInvitesMember_isAllowed() {
        actorHasRole(WorkspaceRole.ADMIN);
        InvitationCreateRequest request = inviteRequest("bob@example.com", WorkspaceRole.MEMBER);
        when(workspaceMapper.toEntity(request)).thenReturn(new WorkspaceInvitation());

        workspaceService.createInvitation(workspacePublicId, request, currentUser);

        verify(invitationRepository).save(any());
    }

    @Test
    void createInvitation_whenCallerIsMember_isForbidden() {
        actorHasRole(WorkspaceRole.MEMBER);

        assertThatThrownBy(() -> workspaceService.createInvitation(workspacePublicId,
                inviteRequest("bob@example.com", WorkspaceRole.MEMBER), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.FORBIDDEN));

        verify(invitationRepository, never()).save(any());
    }

    @Test
    void createInvitation_whenCallerIsNotAMember_isNotFound() {
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(1L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.createInvitation(workspacePublicId,
                inviteRequest("bob@example.com", WorkspaceRole.MEMBER), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verify(invitationRepository, never()).save(any());
    }

    @Test
    void createInvitation_whenInvitingAsOwner_isForbidden() {
        actorHasRole(WorkspaceRole.OWNER);

        assertThatThrownBy(() -> workspaceService.createInvitation(workspacePublicId,
                inviteRequest("bob@example.com", WorkspaceRole.OWNER), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void createInvitation_whenAdminInvitesAdmin_isForbidden() {
        actorHasRole(WorkspaceRole.ADMIN);

        assertThatThrownBy(() -> workspaceService.createInvitation(workspacePublicId,
                inviteRequest("bob@example.com", WorkspaceRole.ADMIN), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void createInvitation_whenInviteeIsAlreadyMember_isBadRequest() {
        actorHasRole(WorkspaceRole.OWNER);
        User bob = new User();
        bob.setId(20L);
        when(userRepository.findByEmail("bob@example.com")).thenReturn(bob);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(1L, 20L))
                .thenReturn(Optional.of(memberWithRole(WorkspaceRole.MEMBER)));

        assertThatThrownBy(() -> workspaceService.createInvitation(workspacePublicId,
                inviteRequest("bob@example.com", WorkspaceRole.MEMBER), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.BAD_REQUEST));

        verify(invitationRepository, never()).save(any());
    }

    @Test
    void createInvitation_whenPendingInvitationExists_isBadRequest() {
        actorHasRole(WorkspaceRole.OWNER);
        when(invitationRepository.existsByWorkspaceIdAndEmailAndStatusAndExpiresAtAfter(
                any(), any(), any(), any())).thenReturn(true);

        assertThatThrownBy(() -> workspaceService.createInvitation(workspacePublicId,
                inviteRequest("bob@example.com", WorkspaceRole.MEMBER), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.BAD_REQUEST));

        verify(invitationRepository, never()).save(any());
    }

    // ---------- acceptInvitation ----------

    private WorkspaceInvitation pendingInvitationFor(String email, String rawToken) throws Exception {
        WorkspaceInvitation invitation = new WorkspaceInvitation();
        invitation.setEmail(email);
        invitation.setWorkspace(workspace);
        invitation.setRoleName(WorkspaceRole.MEMBER);
        invitation.setStatus(WorkspaceInvitationStatus.PENDING);
        invitation.setExpiresAt(LocalDateTime.now().plusDays(3));
        invitation.setTokenHash(sha256(rawToken));
        when(invitationRepository.findByTokenHash(sha256(rawToken))).thenReturn(Optional.of(invitation));
        return invitation;
    }

    private AcceptInvitationRequest acceptRequest(String token) {
        AcceptInvitationRequest request = new AcceptInvitationRequest();
        request.setToken(token);
        return request;
    }

    @Test
    void acceptInvitation_whenValid_addsMemberAndMarksAccepted() throws Exception {
        WorkspaceInvitation invitation = pendingInvitationFor("actor@example.com", "raw-token");
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(1L, 10L)).thenReturn(Optional.empty());
        when(invitationRepository.save(invitation)).thenReturn(invitation);
        WorkspaceInvitationDto dto = new WorkspaceInvitationDto();
        when(workspaceMapper.toDto(invitation)).thenReturn(dto);

        WorkspaceInvitationDto result = workspaceService.acceptInvitation(acceptRequest("raw-token"), currentUser);

        assertThat(result).isSameAs(dto);
        ArgumentCaptor<WorkspaceMember> member = ArgumentCaptor.forClass(WorkspaceMember.class);
        verify(workspaceMemberRepository).save(member.capture());
        assertThat(member.getValue().getUser()).isSameAs(actor);
        assertThat(member.getValue().getWorkspace()).isSameAs(workspace);
        assertThat(member.getValue().getRoleName()).isEqualTo(WorkspaceRole.MEMBER);
        assertThat(invitation.getStatus()).isEqualTo(WorkspaceInvitationStatus.ACCEPTED);
        assertThat(invitation.getAcceptedAt()).isNotNull();
    }

    @Test
    void acceptInvitation_whenExpired_isUnprocessable() throws Exception {
        WorkspaceInvitation invitation = pendingInvitationFor("actor@example.com", "raw-token");
        invitation.setExpiresAt(LocalDateTime.now().minusMinutes(1));

        assertThatThrownBy(() -> workspaceService.acceptInvitation(acceptRequest("raw-token"), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

        verify(workspaceMemberRepository, never()).save(any());
    }

    @Test
    void acceptInvitation_whenAlreadyAccepted_isConflict() throws Exception {
        WorkspaceInvitation invitation = pendingInvitationFor("actor@example.com", "raw-token");
        invitation.setStatus(WorkspaceInvitationStatus.ACCEPTED);

        assertThatThrownBy(() -> workspaceService.acceptInvitation(acceptRequest("raw-token"), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.CONFLICT));

        verify(workspaceMemberRepository, never()).save(any());
    }

    @Test
    void acceptInvitation_whenCancelled_isConflict() throws Exception {
        WorkspaceInvitation invitation = pendingInvitationFor("actor@example.com", "raw-token");
        invitation.setStatus(WorkspaceInvitationStatus.CANCELLED);

        assertThatThrownBy(() -> workspaceService.acceptInvitation(acceptRequest("raw-token"), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void acceptInvitation_whenInvitationIsForAnotherEmail_isNotFound() throws Exception {
        pendingInvitationFor("someone-else@example.com", "raw-token");

        assertThatThrownBy(() -> workspaceService.acceptInvitation(acceptRequest("raw-token"), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verify(workspaceMemberRepository, never()).save(any());
    }

    @Test
    void acceptInvitation_whenTokenUnknown_isNotFound() {
        when(invitationRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.acceptInvitation(acceptRequest("nope"), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void acceptInvitation_whenAlreadyMember_isConflict() throws Exception {
        pendingInvitationFor("actor@example.com", "raw-token");
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(1L, 10L))
                .thenReturn(Optional.of(memberWithRole(WorkspaceRole.MEMBER)));

        assertThatThrownBy(() -> workspaceService.acceptInvitation(acceptRequest("raw-token"), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.CONFLICT));

        verify(workspaceMemberRepository, never()).save(any());
    }

    // ---------- getInvitations ----------

    @Test
    void getInvitations_whenCallerIsMember_isForbidden() {
        actorHasRole(WorkspaceRole.MEMBER);

        assertThatThrownBy(() -> workspaceService.getInvitations(workspacePublicId,
                new com.backend.devflow.http.PageRequestCustom(), currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.FORBIDDEN));
    }

    // ---------- deleteInvitation ----------

    @Test
    void deleteInvitation_marksInvitationCancelled() {
        UUID invitationId = UUID.randomUUID();
        WorkspaceInvitation invitation = new WorkspaceInvitation();
        invitation.setStatus(WorkspaceInvitationStatus.PENDING);
        when(invitationRepository.findByWorkspaceIdAndPublicId(1L, invitationId)).thenReturn(Optional.of(invitation));

        workspaceService.deleteInvitation(workspacePublicId, invitationId, currentUser);

        verify(workspaceAccessPolicy).require(workspacePublicId, currentUser,
                List.of(WorkspaceRole.OWNER, WorkspaceRole.ADMIN));
        assertThat(invitation.getStatus()).isEqualTo(WorkspaceInvitationStatus.CANCELLED);
        verify(invitationRepository).save(invitation);
    }

    @Test
    void deleteInvitation_whenInvitationBelongsToAnotherWorkspace_isNotFound() {
        UUID invitationId = UUID.randomUUID();
        when(invitationRepository.findByWorkspaceIdAndPublicId(1L, invitationId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.deleteInvitation(workspacePublicId, invitationId, currentUser))
                .isInstanceOf(BaseException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verify(invitationRepository, never()).save(any());
    }
}
