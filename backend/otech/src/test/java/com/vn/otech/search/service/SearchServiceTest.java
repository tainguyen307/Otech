package com.vn.otech.search.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.GroupPostStatus;
import com.vn.otech.entity.User;
import com.vn.otech.post.dto.PostResponse;
import com.vn.otech.post.service.PostService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class SearchServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private PostService postService;

    @Test
    void searchReturnsPublicPeopleAndMatchingPostsUsingTrimmedQuery() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFullName("Ada Lovelace");
        user.setAvatarUrl("https://example.com/ada.png");
        user.setBio("Community member");
        PostResponse post = new PostResponse(
                UUID.randomUUID(), UUID.randomUUID(), user.getId(), user.getFullName(), "", "", "", List.of(), "A post",
                "", GroupPostStatus.APPROVED, 0, 0, 0, false);
        when(userRepository.findByStatusAndFullNameContainingIgnoreCase(
                        eq(AccountStatus.ACTIVE), eq("Ada"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(user)));
        when(postService.searchPosts(eq("Ada"), isNull(), any(Pageable.class)))
                .thenReturn(List.of(post));

        var result = new SearchService(userRepository, postService).search("  Ada  ", null);

        assertEquals(1, result.users().size());
        assertEquals(user.getId(), result.users().getFirst().id());
        assertEquals(user.getFullName(), result.users().getFirst().fullName());
        assertEquals(1, result.posts().size());
        assertEquals(post.id(), result.posts().getFirst().id());
    }

    @Test
    void blankQueryReturnsNoResultsWithoutCallingRepositories() {
        var result = new SearchService(userRepository, postService).search("  ", null);

        assertTrue(result.users().isEmpty());
        assertTrue(result.posts().isEmpty());
        verify(userRepository, never())
                .findByStatusAndFullNameContainingIgnoreCase(any(), any(), any());
        verify(postService, never()).searchPosts(any(), any(), any());
    }
}
