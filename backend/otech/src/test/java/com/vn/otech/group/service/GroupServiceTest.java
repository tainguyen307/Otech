package com.vn.otech.group.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.Category;
import com.vn.otech.entity.Group;
import com.vn.otech.entity.GroupMember;
import com.vn.otech.entity.GroupPostStatus;
import com.vn.otech.entity.GroupVisibility;
import com.vn.otech.entity.NotificationType;
import com.vn.otech.entity.Post;
import com.vn.otech.entity.Role;
import com.vn.otech.entity.RoleName;
import com.vn.otech.entity.User;
import com.vn.otech.group.dto.GroupRequest;
import com.vn.otech.group.repository.GroupJoinRequestRepository;
import com.vn.otech.group.repository.GroupMemberRepository;
import com.vn.otech.group.repository.GroupProjection;
import com.vn.otech.group.repository.GroupRepository;
import com.vn.otech.market.repository.CategoryRepository;
import com.vn.otech.notification.service.NotificationService;
import com.vn.otech.post.dto.PostRequest;
import com.vn.otech.post.dto.PostResponse;
import com.vn.otech.post.repository.PostImageRepository;
import com.vn.otech.post.repository.PostRepository;
import com.vn.otech.post.service.PostService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class GroupServiceTest {
    @Mock private GroupRepository groupRepository;
    @Mock private GroupMemberRepository memberRepository;
    @Mock private GroupJoinRequestRepository joinRequestRepository;
    @Mock private PostRepository postRepository;
    @Mock private PostImageRepository postImageRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private UserRepository userRepository;
    @Mock private PostService postService;
    @Mock private NotificationService notificationService;

    @Test
    void listTrimsSearchAndReturnsCategoryAndPagingMetadata() {
        UUID categoryId = UUID.randomUUID();
        GroupProjection group = projection(UUID.randomUUID(), categoryId);
        when(groupRepository.findDiscoverableGroups(eq("books"), eq(categoryId), any()))
                .thenReturn(new PageImpl<>(List.of(group), PageRequest.of(0, 24), 1));

        var result = service().listGroups("  books  ", categoryId, 0, 24);

        assertEquals(group.getId(), result.items().getFirst().id());
        assertEquals("Books", result.items().getFirst().categoryName());
        assertEquals(1, result.totalElements());
        assertEquals(1, result.totalPages());
        verify(groupRepository).findDiscoverableGroups(eq("books"), eq(categoryId), any());
    }

    @Test
    void listJoinedGroupsReturnsMembershipDetailsAndPagingMetadata() {
        UUID memberId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        User member = user(memberId, "member@example.com", "Member");
        GroupProjection group = projection(UUID.randomUUID(), categoryId);
        when(userRepository.findByEmailIgnoreCase(member.getEmail())).thenReturn(Optional.of(member));
        when(groupRepository.findJoinedGroups(eq(memberId), any()))
                .thenReturn(new PageImpl<>(List.of(group), PageRequest.of(0, 24), 1));

        var result = service().listJoinedGroups(member.getEmail(), 0, 24);

        assertEquals(group.getId(), result.items().getFirst().id());
        assertEquals("MEMBER", result.items().getFirst().viewerRole());
        assertTrue(result.items().getFirst().member());
        assertEquals(1, result.totalElements());
        verify(groupRepository).findJoinedGroups(eq(memberId), any());
    }

    @Test
    void rejectsPageSizesAboveMaximum() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service().listGroups(null, null, 0, 49));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void newGroupsRequirePostApprovalByDefaultAndAddOwnerAsMember() {
        UUID ownerId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        User owner = user(ownerId, "owner@example.com", "Owner");
        Category category = new Category();
        category.setId(categoryId);
        category.setName("Books");
        when(userRepository.findByEmailIgnoreCase(owner.getEmail())).thenReturn(Optional.of(owner));
        when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(category));
        when(groupRepository.saveAndFlush(any(Group.class))).thenAnswer(invocation -> {
            Group group = invocation.getArgument(0);
            group.setId(UUID.randomUUID());
            group.setCreatedAt(LocalDateTime.now());
            return group;
        });
        when(memberRepository.countById_GroupId(any())).thenReturn(1L);
        when(postRepository.countByGroup_IdAndStatusAndHiddenFalse(any(), eq(GroupPostStatus.APPROVED))).thenReturn(0L);

        var result = service().createGroup(owner.getEmail(), new GroupRequest(
                "Local books", "Buy and sell used books", categoryId, GroupVisibility.PUBLIC, null, null, null));

        assertEquals("OWNER", result.viewerRole());
        assertTrue(result.member());
        assertTrue(result.requirePostApproval());
        assertEquals(categoryId, result.categoryId());
        verify(memberRepository).save(any());
    }

    @Test
    void memberPostsWaitForReviewWhenGroupRequiresApproval() {
        UUID authorId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        User author = user(authorId, "member@example.com", "Member");
        User owner = user(ownerId, "owner@example.com", "Owner");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        group.setVisibility(GroupVisibility.PUBLIC);
        group.setRequirePostApproval(true);
        when(userRepository.findByEmailIgnoreCase(author.getEmail())).thenReturn(Optional.of(author));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.existsById_GroupIdAndId_UserId(groupId, authorId)).thenReturn(true);
        when(postRepository.saveAndFlush(any(Post.class))).thenAnswer(invocation -> {
            Post post = invocation.getArgument(0);
            post.setId(UUID.randomUUID());
            post.setCreatedAt(LocalDateTime.now());
            return post;
        });
        when(postService.toPostResponse(any(Post.class), eq(authorId))).thenAnswer(invocation -> {
            Post post = invocation.getArgument(0);
            return new PostResponse(
                    post.getId(), groupId, authorId, author.getFullName(), "", "", "", List.of(),
                    post.getContent(), "", post.getStatus(), 0, 0, 0, false);
        });

        var result = service().createPost(author.getEmail(), groupId, new PostRequest("A listing", null));

        assertEquals(GroupPostStatus.PENDING, result.status());
        assertEquals("A listing", result.content());
        assertEquals(groupId, result.groupId());
    }

    @Test
    void anonymousViewerReceivesPostResponsesForAPublicGroup() {
        Group group = new Group();
        group.setId(UUID.randomUUID());
        group.setVisibility(GroupVisibility.PUBLIC);
        UUID postId = UUID.randomUUID();
        PostResponse post = new PostResponse(
                postId, group.getId(), UUID.randomUUID(), "Author", "@author", "now", "", List.of(),
                "Approved post", "Community post", GroupPostStatus.APPROVED, 0, 0, 0, false);
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(postService.listPostsByGroup(group.getId(), null)).thenReturn(List.of(post));

        var posts = service().listGroupPosts(null, group.getId());

        assertEquals(1, posts.size());
        assertEquals(postId, posts.getFirst().id());
    }

    @Test
    void groupModeratorsCanListRejectedPosts() {
        UUID groupId = UUID.randomUUID();
        UUID moderatorId = UUID.randomUUID();
        User moderator = user(moderatorId, "moderator@example.com", "Moderator");
        Group group = new Group();
        group.setId(groupId);
        group.setVisibility(GroupVisibility.PUBLIC);
        GroupMember membership = new GroupMember();
        membership.setRole("MODERATOR");
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, moderatorId))
                .thenReturn(Optional.of(membership));

        service().listRejectedPosts(moderator.getEmail(), groupId);

        verify(postService).listGroupPostsByStatus(groupId, GroupPostStatus.REJECTED, moderator.getEmail());
    }

    @Test
    void groupModeratorsCanListHiddenPosts() {
        UUID groupId = UUID.randomUUID();
        UUID moderatorId = UUID.randomUUID();
        User moderator = user(moderatorId, "moderator@example.com", "Moderator");
        Group group = new Group();
        group.setId(groupId);
        GroupMember membership = new GroupMember();
        membership.setRole("MODERATOR");
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, moderatorId))
                .thenReturn(Optional.of(membership));

        service().listHiddenPosts(moderator.getEmail(), groupId);

        verify(postService).listHiddenGroupPosts(groupId, moderator.getEmail());
    }

    @Test
    void moderatorsCanListGroupMembersWithTheirRoles() {
        UUID groupId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        User moderator = user(UUID.randomUUID(), "moderator@example.com", "Moderator");
        User memberUser = user(UUID.randomUUID(), "member@example.com", "Member");
        memberUser.setAvatarUrl("https://example.com/avatar.png");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        GroupMember moderatorMembership = new GroupMember();
        moderatorMembership.setRole("MODERATOR");
        GroupMember member = new GroupMember();
        member.setUser(memberUser);
        member.setRole("MEMBER");
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, moderator.getId()))
                .thenReturn(Optional.of(moderatorMembership));
        when(memberRepository.findById_GroupIdOrderByUser_FullName(groupId)).thenReturn(List.of(member));

        var members = service().listMembers(moderator.getEmail(), groupId);

        assertEquals(1, members.size());
        assertEquals(memberUser.getId(), members.getFirst().userId());
        assertEquals("Member", members.getFirst().fullName());
        assertEquals("https://example.com/avatar.png", members.getFirst().avatarUrl());
        assertEquals("MEMBER", members.getFirst().role());
    }

    @Test
    void nonModeratorCannotListGroupMembers() {
        UUID groupId = UUID.randomUUID();
        User member = user(UUID.randomUUID(), "member@example.com", "Member");
        Group group = new Group();
        group.setId(groupId);
        when(userRepository.findByEmailIgnoreCase(member.getEmail())).thenReturn(Optional.of(member));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));

        var exception = assertThrows(ResponseStatusException.class,
                () -> service().listMembers(member.getEmail(), groupId));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(memberRepository, never()).findById_GroupIdOrderByUser_FullName(groupId);
    }

    @Test
    void moderatorCanRemoveRegularGroupMember() {
        UUID groupId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        User moderator = user(UUID.randomUUID(), "moderator@example.com", "Moderator");
        User memberUser = user(UUID.randomUUID(), "member@example.com", "Member");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        GroupMember moderatorMembership = new GroupMember();
        moderatorMembership.setRole("MODERATOR");
        GroupMember member = new GroupMember();
        member.setUser(memberUser);
        member.setRole("MEMBER");
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, moderator.getId()))
                .thenReturn(Optional.of(moderatorMembership));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, memberUser.getId()))
                .thenReturn(Optional.of(member));

        service().removeMember(moderator.getEmail(), groupId, memberUser.getId());

        verify(memberRepository).delete(member);
    }

    @Test
    void moderatorCannotRemoveMemberFromAnotherGroup() {
        UUID groupId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        User moderator = user(UUID.randomUUID(), "moderator@example.com", "Moderator");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        GroupMember moderatorMembership = new GroupMember();
        moderatorMembership.setRole("MODERATOR");
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, moderator.getId()))
                .thenReturn(Optional.of(moderatorMembership));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, memberId)).thenReturn(Optional.empty());

        var exception = assertThrows(ResponseStatusException.class,
                () -> service().removeMember(moderator.getEmail(), groupId, memberId));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(memberRepository, never()).delete(any(GroupMember.class));
    }

    @Test
    void moderatorCannotRemoveAnotherModeratorOrTheOwner() {
        UUID groupId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        User moderator = user(UUID.randomUUID(), "moderator@example.com", "Moderator");
        User otherModerator = user(UUID.randomUUID(), "other@example.com", "Other Moderator");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        GroupMember moderatorMembership = new GroupMember();
        moderatorMembership.setRole("MODERATOR");
        GroupMember otherModeratorMembership = new GroupMember();
        otherModeratorMembership.setUser(otherModerator);
        otherModeratorMembership.setRole("MODERATOR");
        GroupMember ownerMembership = new GroupMember();
        ownerMembership.setUser(owner);
        ownerMembership.setRole("OWNER");
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, moderator.getId()))
                .thenReturn(Optional.of(moderatorMembership));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, otherModerator.getId()))
                .thenReturn(Optional.of(otherModeratorMembership));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, owner.getId()))
                .thenReturn(Optional.of(ownerMembership));

        var moderatorException = assertThrows(ResponseStatusException.class,
                () -> service().removeMember(moderator.getEmail(), groupId, otherModerator.getId()));
        var ownerException = assertThrows(ResponseStatusException.class,
                () -> service().removeMember(moderator.getEmail(), groupId, owner.getId()));

        assertEquals(HttpStatus.FORBIDDEN, moderatorException.getStatusCode());
        assertEquals(HttpStatus.CONFLICT, ownerException.getStatusCode());
        verify(memberRepository, never()).delete(any(GroupMember.class));
    }

    @Test
    void ownerCanRemoveModeratorButCannotRemoveThemselves() {
        UUID groupId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        User moderator = user(UUID.randomUUID(), "moderator@example.com", "Moderator");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        GroupMember moderatorMembership = new GroupMember();
        moderatorMembership.setUser(moderator);
        moderatorMembership.setRole("MODERATOR");
        GroupMember ownerMembership = new GroupMember();
        ownerMembership.setUser(owner);
        ownerMembership.setRole("OWNER");
        when(userRepository.findByEmailIgnoreCase(owner.getEmail())).thenReturn(Optional.of(owner));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, moderator.getId()))
                .thenReturn(Optional.of(moderatorMembership));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, owner.getId()))
                .thenReturn(Optional.of(ownerMembership));

        service().removeMember(owner.getEmail(), groupId, moderator.getId());
        var exception = assertThrows(ResponseStatusException.class,
                () -> service().removeMember(owner.getEmail(), groupId, owner.getId()));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(memberRepository).delete(moderatorMembership);
        verify(memberRepository, never()).delete(ownerMembership);
    }

    @Test
    void ownerCanChangeMemberRole() {
        UUID groupId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        User memberUser = user(UUID.randomUUID(), "member@example.com", "Member");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        GroupMember member = new GroupMember();
        member.setUser(memberUser);
        member.setRole("MEMBER");
        when(userRepository.findByEmailIgnoreCase(owner.getEmail())).thenReturn(Optional.of(owner));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, memberUser.getId()))
                .thenReturn(Optional.of(member));

        service().updateMemberRole(owner.getEmail(), groupId, memberUser.getId(), "MODERATOR");

        assertEquals("MODERATOR", member.getRole());
    }

    @Test
    void moderatorCannotChangeMemberRole() {
        UUID groupId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        User moderator = user(UUID.randomUUID(), "moderator@example.com", "Moderator");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));

        var exception = assertThrows(ResponseStatusException.class,
                () -> service().updateMemberRole(moderator.getEmail(), groupId, UUID.randomUUID(), "MODERATOR"));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(memberRepository, never()).findById_GroupIdAndId_UserId(eq(groupId), any());
    }

    @Test
    void nonModeratorCannotListHiddenPosts() {
        UUID groupId = UUID.randomUUID();
        User member = user(UUID.randomUUID(), "member@example.com", "Member");
        Group group = new Group();
        group.setId(groupId);
        when(userRepository.findByEmailIgnoreCase(member.getEmail())).thenReturn(Optional.of(member));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));

        var exception = assertThrows(ResponseStatusException.class,
                () -> service().listHiddenPosts(member.getEmail(), groupId));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verifyNoInteractions(postService);
    }

    @Test
    void moderatorRestoresHiddenPostWithinItsGroupAndKeepsItsStatus() {
        UUID groupId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        User moderator = user(UUID.randomUUID(), "moderator@example.com", "Moderator");
        Group group = new Group();
        group.setId(groupId);
        Post post = new Post();
        post.setId(postId);
        post.setGroup(group);
        post.setHidden(true);
        post.setStatus(GroupPostStatus.REJECTED);
        GroupMember membership = new GroupMember();
        membership.setRole("MODERATOR");
        PostResponse response = new PostResponse(
                postId, groupId, UUID.randomUUID(), "Author", "@author", "now", "", List.of(),
                "Rejected post", "Community post", GroupPostStatus.REJECTED, 0, 0, 0, false);
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, moderator.getId()))
                .thenReturn(Optional.of(membership));
        when(postRepository.findByIdAndGroup_IdAndHiddenTrue(postId, groupId)).thenReturn(Optional.of(post));
        when(postRepository.save(post)).thenReturn(post);
        when(postService.toPostResponse(post, moderator.getId())).thenReturn(response);

        PostResponse restored = service().restorePost(moderator.getEmail(), groupId, postId);

        assertFalse(post.isHidden());
        assertEquals(GroupPostStatus.REJECTED, post.getStatus());
        assertEquals(GroupPostStatus.REJECTED, restored.status());
        verify(postRepository).findByIdAndGroup_IdAndHiddenTrue(postId, groupId);
    }

    @Test
    void restoringPostFromAnotherGroupReturnsNotFound() {
        UUID groupId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        User manager = user(UUID.randomUUID(), "manager@example.com", "Manager");
        Role role = new Role();
        role.setName(RoleName.MANAGER);
        manager.setRole(role);
        Group group = new Group();
        group.setId(groupId);
        when(userRepository.findByEmailIgnoreCase(manager.getEmail())).thenReturn(Optional.of(manager));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));

        var exception = assertThrows(ResponseStatusException.class,
                () -> service().restorePost(manager.getEmail(), groupId, postId));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(postRepository).findByIdAndGroup_IdAndHiddenTrue(postId, groupId);
        verifyNoInteractions(postService);
    }

    @Test
    void globalManagersAreExposedAsGroupModerators() {
        UUID groupId = UUID.randomUUID();
        User manager = user(UUID.randomUUID(), "manager@example.com", "Manager");
        Role role = new Role();
        role.setName(RoleName.MANAGER);
        manager.setRole(role);
        Group group = new Group();
        group.setId(groupId);
        group.setVisibility(GroupVisibility.PRIVATE);
        when(userRepository.findByEmailIgnoreCase(manager.getEmail())).thenReturn(Optional.of(manager));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));

        var result = service().getGroup(groupId, manager.getEmail());

        assertEquals("MODERATOR", result.viewerRole());
        assertFalse(result.member());
    }

    @Test
    void hidingGroupPreservesItsPostsAndJoinRequests() {
        UUID groupId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        when(userRepository.findByEmailIgnoreCase(owner.getEmail())).thenReturn(Optional.of(owner));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));

        service().hideGroup(owner.getEmail(), groupId);

        assertTrue(group.isHidden());
        verify(groupRepository).save(group);
        verify(groupRepository, never()).delete(group);
        verifyNoInteractions(joinRequestRepository, postRepository);
    }

    @Test
    void nonOwnerNonAdminCannotHideGroup() {
        UUID groupId = UUID.randomUUID();
        User member = user(UUID.randomUUID(), "member@example.com", "Member");
        Group group = new Group();
        group.setId(groupId);
        when(userRepository.findByEmailIgnoreCase(member.getEmail())).thenReturn(Optional.of(member));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));

        var exception = assertThrows(ResponseStatusException.class,
                () -> service().hideGroup(member.getEmail(), groupId));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(groupRepository, never()).save(any(Group.class));
    }

    @Test
    void globalManagerCannotEditAnotherMembersPost() {
        UUID groupId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        User moderator = user(UUID.randomUUID(), "moderator@example.com", "Moderator");
        Role role = new Role();
        role.setName(RoleName.MANAGER);
        moderator.setRole(role);
        User author = user(UUID.randomUUID(), "author@example.com", "Author");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(user(UUID.randomUUID(), "owner@example.com", "Owner"));
        Post post = new Post();
        post.setId(postId);
        post.setGroup(group);
        post.setAuthor(author);
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(postRepository.findByIdAndGroup_IdAndHiddenFalse(postId, groupId)).thenReturn(Optional.of(post));

        var exception = assertThrows(ResponseStatusException.class,
                () -> service().updatePost(moderator.getEmail(), groupId, postId,
                        new PostRequest("Changed", null)));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(postRepository, never()).save(any());
        verifyNoInteractions(postImageRepository);
    }

    @Test
    void moderatorCanHideAnotherMembersPost() {
        UUID groupId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        User moderator = user(UUID.randomUUID(), "moderator@example.com", "Moderator");
        Group group = new Group();
        group.setId(groupId);
        Post post = new Post();
        post.setId(postId);
        post.setGroup(group);
        GroupMember membership = new GroupMember();
        membership.setRole("MODERATOR");
        when(userRepository.findByEmailIgnoreCase(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, moderator.getId()))
                .thenReturn(Optional.of(membership));
        when(postRepository.findByIdAndGroup_IdAndHiddenFalse(postId, groupId)).thenReturn(Optional.of(post));

        service().hidePost(moderator.getEmail(), groupId, postId);

        assertTrue(post.isHidden());
        verify(postRepository).save(post);
    }

    @Test
    void postAuthorCanHideTheirOwnGroupPost() {
        UUID groupId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        User author = user(UUID.randomUUID(), "author@example.com", "Author");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        Post post = new Post();
        post.setId(postId);
        post.setGroup(group);
        post.setAuthor(author);
        when(userRepository.findByEmailIgnoreCase(author.getEmail())).thenReturn(Optional.of(author));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(postRepository.findByIdAndGroup_IdAndHiddenFalse(postId, groupId)).thenReturn(Optional.of(post));

        service().hidePost(author.getEmail(), groupId, postId);

        assertTrue(post.isHidden());
        verify(postRepository).save(post);
    }

    @Test
    void nonAuthorNonModeratorCannotHideGroupPost() {
        UUID groupId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        User member = user(UUID.randomUUID(), "member@example.com", "Member");
        User author = user(UUID.randomUUID(), "author@example.com", "Author");
        Group group = new Group();
        group.setId(groupId);
        group.setOwner(owner);
        Post post = new Post();
        post.setId(postId);
        post.setGroup(group);
        post.setAuthor(author);
        when(userRepository.findByEmailIgnoreCase(member.getEmail())).thenReturn(Optional.of(member));
        when(groupRepository.findById(groupId)).thenReturn(Optional.of(group));
        when(postRepository.findByIdAndGroup_IdAndHiddenFalse(postId, groupId)).thenReturn(Optional.of(post));
        when(memberRepository.findById_GroupIdAndId_UserId(groupId, member.getId())).thenReturn(Optional.empty());

        var exception = assertThrows(ResponseStatusException.class,
                () -> service().hidePost(member.getEmail(), groupId, postId));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        assertFalse(post.isHidden());
        verify(postRepository, never()).save(any(Post.class));
    }

    @Test
    void anonymousViewerCannotListPrivateGroupPosts() {
        Group group = new Group();
        group.setId(UUID.randomUUID());
        group.setVisibility(GroupVisibility.PRIVATE);
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));

        var exception = assertThrows(
                ResponseStatusException.class, () -> service().listGroupPosts(null, group.getId()));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verifyNoInteractions(postRepository, postService);
    }

    @Test
    void privateGroupNotifiesOwnerOnlyWhenANewJoinRequestIsCreated() {
        User requester = user(UUID.randomUUID(), "member@example.com", "Member");
        User owner = user(UUID.randomUUID(), "owner@example.com", "Owner");
        Group group = new Group();
        group.setId(UUID.randomUUID());
        group.setName("Local books");
        group.setOwner(owner);
        group.setVisibility(GroupVisibility.PRIVATE);
        when(userRepository.findByEmailIgnoreCase(requester.getEmail())).thenReturn(Optional.of(requester));
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(memberRepository.existsById_GroupIdAndId_UserId(group.getId(), requester.getId())).thenReturn(false);
        when(joinRequestRepository.existsByGroup_IdAndUser_IdAndStatus(group.getId(), requester.getId(), "PENDING"))
                .thenReturn(false, true);

        assertEquals("PENDING", service().joinGroup(requester.getEmail(), group.getId()));
        assertEquals("PENDING", service().joinGroup(requester.getEmail(), group.getId()));

        verify(joinRequestRepository).save(any());
        verify(notificationService).create(
                owner,
                NotificationType.GROUP_JOIN_REQUEST,
                "New join request",
                "Member asked to join Local books.",
                group.getId());
    }

    private GroupService service() {
        return new GroupService(
                groupRepository,
                memberRepository,
                joinRequestRepository,
                postRepository,
                postImageRepository,
                categoryRepository,
                userRepository,
                postService,
                notificationService);
    }

    private User user(UUID id, String email, String name) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setFullName(name);
        user.setStatus(AccountStatus.ACTIVE);
        return user;
    }

    private GroupProjection projection(UUID id, UUID categoryId) {
        return new GroupProjection() {
            public UUID getId() { return id; }
            public String getName() { return "Book circle"; }
            public String getDescription() { return "A group for used books"; }
            public String getAvatarUrl() { return null; }
            public String getCoverUrl() { return null; }
            public UUID getCategoryId() { return categoryId; }
            public String getCategoryName() { return "Books"; }
            public String getVisibility() { return "PUBLIC"; }
            public Boolean getRequirePostApproval() { return true; }
            public String getOwnerName() { return "Owner"; }
            public Long getMemberCount() { return 3L; }
            public Long getPostCount() { return 2L; }
            public LocalDateTime getCreatedAt() { return LocalDateTime.now(); }
        };
    }
}
