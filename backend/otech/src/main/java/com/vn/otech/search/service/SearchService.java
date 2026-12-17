package com.vn.otech.search.service;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.post.service.PostService;
import com.vn.otech.search.dto.SearchResponse;
import com.vn.otech.search.dto.UserSearchResult;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SearchService {
    private static final int RESULT_LIMIT = 20;

    private final UserRepository userRepository;
    private final PostService postService;

    public SearchService(UserRepository userRepository, PostService postService) {
        this.userRepository = userRepository;
        this.postService = postService;
    }

    public SearchResponse search(String query, String viewerEmail) {
        String normalizedQuery = query == null ? "" : query.trim();
        if (normalizedQuery.isEmpty()) {
            return new SearchResponse(List.of(), List.of());
        }

        var pageable = PageRequest.of(0, RESULT_LIMIT, Sort.by("fullName").ascending());
        List<UserSearchResult> users = userRepository
                .findByStatusAndFullNameContainingIgnoreCase(
                        AccountStatus.ACTIVE, normalizedQuery, pageable)
                .map(user -> new UserSearchResult(
                        user.getId(), user.getFullName(), user.getAvatarUrl(), user.getBio()))
                .getContent();

        return new SearchResponse(
                users,
                postService.searchPosts(
                        normalizedQuery,
                        viewerEmail,
                        PageRequest.of(0, RESULT_LIMIT, Sort.by("createdAt").descending())));
    }
}
