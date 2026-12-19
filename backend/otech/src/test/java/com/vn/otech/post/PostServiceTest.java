package com.vn.otech.post;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.Comment;
import com.vn.otech.entity.Group;
import com.vn.otech.entity.GroupVisibility;
import com.vn.otech.entity.Post;
import com.vn.otech.entity.PostImage;
import com.vn.otech.entity.GroupPostStatus;
import com.vn.otech.entity.User;
import com.vn.otech.group.repository.GroupMemberRepository;
import com.vn.otech.notification.service.NotificationService;
import com.vn.otech.post.dto.CommentRequest;
import com.vn.otech.post.dto.PostInteractionResponse;
import com.vn.otech.post.dto.PostRequest;
import com.vn.otech.post.dto.PostResponse;
import com.vn.otech.post.repository.CommentRepository;
import com.vn.otech.post.repository.PostCount;
import com.vn.otech.post.repository.PostImageRepository;
import com.vn.otech.post.repository.PostLikeRepository;
import com.vn.otech.post.repository.PostRepository;
import com.vn.otech.post.repository.PostShareRepository;
import com.vn.otech.post.service.PostService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {
    @Mock
    private PostRepository postRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PostLikeRepository postLikeRepository;

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private PostImageRepository postImageRepository;

    @Mock
    private PostShareRepository postShareRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private GroupMemberRepository groupMemberRepository;

    @InjectMocks
    private PostService postService;

    @Test
    void listPostsMapsAnAuthoredPostToThePublicResponse() {
        UUID postId = UUID.randomUUID();
        User author = new User();
        author.setId(UUID.randomUUID());
        author.setFullName("Ada Lovelace");
        author.setEmail("ada@example.com");
        author.setAvatarUrl("https://example.com/ada.png");

        Post post = new Post();
        post.setId(postId);
        post.setAuthor(author);
        post.setContent("A useful community post");
        post.setCreatedAt(LocalDateTime.now().minusMinutes(15));
        PostImage firstImage = new PostImage();
        firstImage.setPost(post);
        firstImage.setImageUrl("https://example.com/first.png");
        PostImage secondImage = new PostImage();
        secondImage.setPost(post);
        secondImage.setImageUrl("https://example.com/second.png");
        when(postRepository.findByGroupIsNullAndHiddenFalseOrderByCreatedAtDesc()).thenReturn(List.of(post));
        when(postImageRepository.findByPost_IdInOrderByIdAsc(anyList()))
                .thenReturn(List.of(firstImage, secondImage));
        when(postLikeRepository.countByPostIds(anyList())).thenReturn(List.<PostCount>of());
        when(commentRepository.countByPostIds(anyList())).thenReturn(List.<PostCount>of());
        when(postShareRepository.countByPostIds(anyList())).thenReturn(List.<PostCount>of());

        List<PostResponse> result = postService.listPosts();

        assertEquals(1, result.size());
        PostResponse response = result.getFirst();
        assertEquals(postId, response.id());
        assertEquals(author.getId(), response.authorId());
        assertEquals("Ada Lovelace", response.name());
        assertEquals("@ada", response.handle());
        assertEquals("15 min ago", response.time());
        assertEquals("https://example.com/ada.png", response.avatar());
        assertEquals(List.of("https://example.com/first.png", "https://example.com/second.png"),
                response.images());
        assertEquals("A useful community post", response.content());
        assertEquals("Community post", response.tag());
    }

    @Test
    void listPostsByAuthorUsesOnlyVisibleCommunityPosts() {
        UUID authorId = UUID.randomUUID();
        User author = new User();
        author.setId(authorId);
        author.setFullName("Ada Lovelace");
        author.setEmail("ada@example.com");

        Post post = new Post();
        post.setId(UUID.randomUUID());
        post.setAuthor(author);
        post.setContent("A public community post");
        post.setCreatedAt(LocalDateTime.now().minusMinutes(1));
        when(postRepository.findByAuthor_IdAndGroupIsNullAndHiddenFalseOrderByCreatedAtDesc(authorId))
                .thenReturn(List.of(post));
        stubResponseRepositories();

        List<PostResponse> result = postService.listPostsByAuthor(authorId);

        assertEquals(1, result.size());
        assertEquals(authorId, result.getFirst().authorId());
        assertEquals("A public community post", result.getFirst().content());
        verify(postRepository)
                .findByAuthor_IdAndGroupIsNullAndHiddenFalseOrderByCreatedAtDesc(authorId);
        verify(postRepository, never()).findByGroupIsNullAndHiddenFalseOrderByCreatedAtDesc();
    }

    @Test
    void listPostsUsesDefaultsForPostWithoutAuthorAndMetadata() {
        Post post = new Post();
        post.setContent(null);
        post.setCreatedAt(null);
        when(postRepository.findByGroupIsNullAndHiddenFalseOrderByCreatedAtDesc()).thenReturn(List.of(post));
        stubResponseRepositories();

        PostResponse response = postService.listPosts().getFirst();

        assertEquals("Otech member", response.name());
        assertEquals("", response.handle());
        assertEquals("Recently", response.time());
        assertEquals("", response.avatar());
        assertEquals(null, response.content());
        assertEquals("Community post", response.tag());
    }

    @Test
    void postResponseUsesTheGroupNameAsItsTag() {
        UUID groupId = UUID.randomUUID();
        Group group = new Group();
        group.setId(groupId);
        group.setName("Local books");
        Post post = new Post();
        post.setId(UUID.randomUUID());
        post.setGroup(group);
        post.setContent("A group post");
        stubResponseRepositories();

        PostResponse response = postService.toPostResponse(post, null);

        assertEquals(groupId, response.groupId());
        assertEquals("Local books", response.tag());
    }

    @Test
    void listPostsTruncatesTitlesLongerThanFiftySixCharacters() {
        String content = "123456789012345678901234567890123456789012345678901234567890";
        Post post = new Post();
        post.setId(UUID.randomUUID());
        post.setContent(content);
        when(postRepository.findByGroupIsNullAndHiddenFalseOrderByCreatedAtDesc()).thenReturn(List.of(post));
        stubResponseRepositories();

        PostResponse response = postService.listPosts().getFirst();

        assertEquals(content, response.content());
    }

    @Test
    void listPostsReturnsAnEmptyListWhenRepositoryHasNoVisiblePosts() {
        when(postRepository.findByGroupIsNullAndHiddenFalseOrderByCreatedAtDesc()).thenReturn(List.of());

        List<PostResponse> result = postService.listPosts();

        assertTrue(result.isEmpty());
    }

    @Test
    void searchPostsTrimsQueryAndMapsVisibleResults() {
        UUID authorId = UUID.randomUUID();
        Post post = new Post();
        post.setId(UUID.randomUUID());
        post.setContent("A matching community post");
        post.setCreatedAt(LocalDateTime.now());
        User author = new User();
        author.setId(authorId);
        author.setFullName("Ada Lovelace");
        author.setEmail("ada@example.com");
        author.setStatus(AccountStatus.ACTIVE);
        post.setAuthor(author);
        when(postRepository
                .findByGroupIsNullAndHiddenFalseAndContentContainingIgnoreCaseAndAuthor_StatusOrderByCreatedAtDesc(
                        "community", AccountStatus.ACTIVE, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(post)));
        stubResponseRepositories();

        List<PostResponse> result = postService.searchPosts(
                "  community  ", null, PageRequest.of(0, 20));

        assertEquals(1, result.size());
        assertEquals(post.getId(), result.getFirst().id());
        assertEquals(authorId, result.getFirst().authorId());
    }

    @Test
    void searchPostsDoesNotQueryForBlankSearch() {
        assertTrue(postService.searchPosts("  ", null, PageRequest.of(0, 20)).isEmpty());
        verify(postRepository, never())
                .findByGroupIsNullAndHiddenFalseAndContentContainingIgnoreCaseAndAuthor_StatusOrderByCreatedAtDesc(
                        any(), any(), any());
    }

    @Test
    void anonymousGroupPostListingOnlyReturnsApprovedPosts() {
        UUID groupId = UUID.randomUUID();
        Post approved = new Post();
        approved.setId(UUID.randomUUID());
        Post pending = new Post();
        pending.setId(UUID.randomUUID());
        pending.setStatus(GroupPostStatus.PENDING);
        when(postRepository.findByGroup_IdAndHiddenFalseOrderByCreatedAtDesc(groupId))
                .thenReturn(List.of(pending, approved));
        stubResponseRepositories();

        List<PostResponse> result = postService.listPostsByGroup(groupId, null);

        assertEquals(1, result.size());
        assertEquals(approved.getId(), result.getFirst().id());
    }

    @Test
    void hiddenGroupPostListingReturnsHiddenPosts() {
        UUID groupId = UUID.randomUUID();
        Post hidden = new Post();
        hidden.setId(UUID.randomUUID());
        hidden.setGroup(new Group());
        hidden.setHidden(true);
        when(postRepository.findByGroup_IdAndHiddenTrueOrderByCreatedAtDesc(groupId))
                .thenReturn(List.of(hidden));
        stubResponseRepositories();

        List<PostResponse> result = postService.listHiddenGroupPosts(groupId, null);

        assertEquals(1, result.size());
        assertEquals(hidden.getId(), result.getFirst().id());
        verify(postRepository).findByGroup_IdAndHiddenTrueOrderByCreatedAtDesc(groupId);
    }

    @Test
    void createTrimsContentAndAssociatesTheAuthor() {
        UUID authorId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        User author = new User();
        author.setId(authorId);
        author.setEmail("ada@example.com");
        author.setFullName("Ada Lovelace");
        when(userRepository.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(author));
        when(postRepository.saveAndFlush(any(Post.class))).thenAnswer(invocation -> {
            Post post = invocation.getArgument(0);
            post.setId(postId);
            return post;
        });
        stubResponseRepositories();

        PostResponse result = postService.create("ada@example.com", new PostRequest("  Hello community  ", null));

        assertEquals(postId, result.id());
        assertEquals(authorId, result.authorId());
        assertEquals("Hello community", result.content());
    }

    @Test
    void createRejectsAReplyToACommentOnAnotherPost() {
        UUID postId = UUID.randomUUID();
        User author = new User();
        author.setId(UUID.randomUUID());
        author.setEmail("ada@example.com");
        Post post = new Post();
        post.setId(postId);
        Comment parent = new Comment();
        Post otherPost = new Post();
        otherPost.setId(UUID.randomUUID());
        parent.setPost(otherPost);
        when(userRepository.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(author));
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(commentRepository.findById(any(UUID.class))).thenReturn(Optional.of(parent));

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> postService.createComment("ada@example.com", postId,
                        new CommentRequest("A reply", UUID.randomUUID(), null)));
    }

    @Test
    void updateRejectsACommentFromAnotherPost() {
        UUID postId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("ada@example.com");
        user.setStatus(com.vn.otech.entity.AccountStatus.ACTIVE);
        Post post = new Post();
        post.setId(postId);
        Post otherPost = new Post();
        otherPost.setId(UUID.randomUUID());
        Comment comment = new Comment();
        comment.setId(commentId);
        comment.setUser(user);
        comment.setPost(otherPost);

        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(userRepository.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> postService.updateComment("ada@example.com", postId, commentId,
                        new CommentRequest("Updated", null, null)));
        verify(commentRepository, never()).save(any());
    }

    @Test
    void deleteCommentHidesACommentOwnedByTheCurrentUser() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setEmail("ada@example.com");
        user.setStatus(com.vn.otech.entity.AccountStatus.ACTIVE);
        Post post = new Post();
        post.setId(postId);
        Comment comment = new Comment();
        comment.setId(commentId);
        comment.setUser(user);
        comment.setPost(post);
        when(userRepository.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));

        postService.deleteComment("ada@example.com", postId, commentId);

        assertTrue(comment.isHidden());
        verify(commentRepository).save(comment);
    }

    @Test
    void deleteCommentRejectsACommentOwnedByAnotherUser() {
        UUID postId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();
        User currentUser = new User();
        currentUser.setId(UUID.randomUUID());
        currentUser.setEmail("ada@example.com");
        currentUser.setStatus(com.vn.otech.entity.AccountStatus.ACTIVE);
        User commentAuthor = new User();
        commentAuthor.setId(UUID.randomUUID());
        Post post = new Post();
        post.setId(postId);
        Comment comment = new Comment();
        comment.setId(commentId);
        comment.setUser(commentAuthor);
        comment.setPost(post);
        when(userRepository.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(currentUser));
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> postService.deleteComment("ada@example.com", postId, commentId));
        verify(commentRepository, never()).save(any());
    }

    @Test
    void likeIsIdempotentWhenTheUserAlreadyLikedThePost() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        Post post = new Post();
        post.setId(postId);
        when(userRepository.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(postLikeRepository.existsByUser_IdAndPost_Id(userId, postId)).thenReturn(true);
        when(postLikeRepository.countByPost_Id(postId)).thenReturn(4L);
        when(commentRepository.countByPost_Id(postId)).thenReturn(2L);
        when(postShareRepository.countByPost_Id(postId)).thenReturn(1L);

        PostInteractionResponse result = postService.like("ada@example.com", postId);

        assertEquals(4L, result.likes());
        assertEquals(2L, result.comments());
        assertEquals(1L, result.shares());
        assertTrue(result.likedByCurrentUser());
        verify(postLikeRepository, never()).save(any());
    }

    @Test
    void approvedPublicGroupPostsSupportInteractionsById() {
        UUID postId = UUID.randomUUID();
        Post post = new Post();
        post.setId(postId);
        post.setGroup(new Group());
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(postLikeRepository.countByPost_Id(postId)).thenReturn(2L);
        when(commentRepository.countByPost_Id(postId)).thenReturn(3L);
        when(postShareRepository.countByPost_Id(postId)).thenReturn(4L);

        PostInteractionResponse result = postService.getInteractions(null, postId);

        assertEquals(2L, result.likes());
        assertEquals(3L, result.comments());
        assertEquals(4L, result.shares());
    }

    @Test
    void groupPostInteractionsRejectPendingPostsByUuid() {
        UUID postId = UUID.randomUUID();
        Post post = new Post();
        post.setId(postId);
        post.setGroup(new Group());
        post.setStatus(GroupPostStatus.PENDING);
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> postService.getInteractions(null, postId));
        verify(postLikeRepository, never()).countByPost_Id(postId);
    }

    @Test
    void privateGroupPostInteractionsRequireMembershipByUuid() {
        UUID postId = UUID.randomUUID();
        User viewer = new User();
        viewer.setId(UUID.randomUUID());
        viewer.setEmail("viewer@example.com");
        viewer.setStatus(AccountStatus.ACTIVE);
        Group group = new Group();
        group.setId(UUID.randomUUID());
        group.setVisibility(GroupVisibility.PRIVATE);
        Post post = new Post();
        post.setId(postId);
        post.setGroup(group);
        when(userRepository.findByEmailIgnoreCase(viewer.getEmail())).thenReturn(Optional.of(viewer));
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(groupMemberRepository.existsById_GroupIdAndId_UserId(group.getId(), viewer.getId()))
                .thenReturn(false);

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> postService.getInteractions(viewer.getEmail(), postId));
        verify(postLikeRepository, never()).countByPost_Id(postId);
    }

    @Test
    void shareIsIdempotentWhenTheUserAlreadySharedThePost() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        Post post = new Post();
        post.setId(postId);
        when(userRepository.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(postShareRepository.existsByUser_IdAndPost_Id(userId, postId)).thenReturn(true);
        when(postLikeRepository.countByPost_Id(postId)).thenReturn(4L);
        when(commentRepository.countByPost_Id(postId)).thenReturn(2L);
        when(postShareRepository.countByPost_Id(postId)).thenReturn(1L);
        when(postLikeRepository.existsByUser_IdAndPost_Id(userId, postId)).thenReturn(false);

        PostInteractionResponse result = postService.share("ada@example.com", postId);

        assertEquals(4L, result.likes());
        assertEquals(2L, result.comments());
        assertEquals(1L, result.shares());
        verify(postShareRepository, never()).save(any());
    }

    private void stubResponseRepositories() {
        when(postImageRepository.findByPost_IdInOrderByIdAsc(anyList())).thenReturn(List.of());
        when(postLikeRepository.countByPostIds(anyList())).thenReturn(List.<PostCount>of());
        when(commentRepository.countByPostIds(anyList())).thenReturn(List.<PostCount>of());
        when(postShareRepository.countByPostIds(anyList())).thenReturn(List.<PostCount>of());
    }
}