package com.vn.otech.report.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.Group;
import com.vn.otech.entity.GroupPostStatus;
import com.vn.otech.entity.GroupVisibility;
import com.vn.otech.entity.Post;
import com.vn.otech.entity.Product;
import com.vn.otech.entity.Report;
import com.vn.otech.entity.ReportStatus;
import com.vn.otech.entity.ReportTargetType;
import com.vn.otech.entity.Role;
import com.vn.otech.entity.RoleName;
import com.vn.otech.entity.User;
import com.vn.otech.group.repository.GroupRepository;
import com.vn.otech.group.repository.GroupMemberRepository;
import com.vn.otech.market.repository.ProductRepository;
import com.vn.otech.post.repository.PostRepository;
import com.vn.otech.report.dto.ReportRequest;
import com.vn.otech.report.dto.ReportResponse;
import com.vn.otech.report.repository.ReportRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {
    @Mock private ReportRepository reportRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProductRepository productRepository;
    @Mock private PostRepository postRepository;
    @Mock private GroupRepository groupRepository;
    @Mock private GroupMemberRepository groupMemberRepository;

    private ReportService reportService;
    private User reporter;

    @BeforeEach
    void setUp() {
        reportService = new ReportService(
                reportRepository, userRepository, productRepository, postRepository, groupRepository,
                groupMemberRepository);
        reporter = user("reporter@example.com", RoleName.USER);
        when(userRepository.findByEmailIgnoreCase(reporter.getEmail())).thenReturn(Optional.of(reporter));
        when(userRepository.findByIdForUpdate(reporter.getId())).thenReturn(Optional.of(reporter));
    }

    @Test
    void createsReportsForUsersProductsPostsAndGroups() {
        UUID targetId = UUID.randomUUID();
        User userTarget = user("target@example.com", RoleName.USER);
        Product product = new Product();
        product.setId(targetId);
        product.setSeller(user("seller@example.com", RoleName.USER));
        Post post = new Post();
        post.setId(targetId);
        post.setAuthor(user("author@example.com", RoleName.USER));
        Group group = new Group();
        group.setId(targetId);
        group.setOwner(user("owner@example.com", RoleName.USER));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(userTarget));
        when(productRepository.findById(targetId)).thenReturn(Optional.of(product));
        when(postRepository.findById(targetId)).thenReturn(Optional.of(post));
        when(groupRepository.findById(targetId)).thenReturn(Optional.of(group));
        when(reportRepository.save(any(Report.class))).thenAnswer(invocation -> {
            Report report = invocation.getArgument(0);
            report.setId(UUID.randomUUID());
            return report;
        });

        for (ReportTargetType targetType : ReportTargetType.values()) {
            ReportResponse response = reportService.createReport(
                    reporter.getEmail(), new ReportRequest(targetType, targetId, "  A clear report reason  "));

            assertEquals(targetType, response.targetType());
            assertEquals(targetId, response.targetId());
            assertEquals(ReportStatus.PENDING, response.status());
        }

        verify(reportRepository, org.mockito.Mockito.times(4)).save(any(Report.class));
    }

    @Test
    void rejectsUnknownTarget() {
        UUID targetId = UUID.randomUUID();
        when(userRepository.findById(targetId)).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () -> reportService.createReport(
                reporter.getEmail(), new ReportRequest(ReportTargetType.USER, targetId, "A valid reason here")));
        verify(reportRepository, never()).save(any(Report.class));
    }

    @Test
    void rejectsSelfReports() {
        when(userRepository.findById(reporter.getId())).thenReturn(Optional.of(reporter));

        assertThrows(ResponseStatusException.class, () -> reportService.createReport(
                reporter.getEmail(), new ReportRequest(ReportTargetType.USER, reporter.getId(), "A valid reason here")));
        verify(reportRepository, never()).save(any(Report.class));
    }

    @Test
    void rejectsHiddenTargets() {
        UUID postId = UUID.randomUUID();
        Post post = new Post();
        post.setId(postId);
        post.setHidden(true);
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));

        assertThrows(ResponseStatusException.class, () -> reportService.createReport(
                reporter.getEmail(), new ReportRequest(ReportTargetType.POST, postId, "A valid reason here")));
        verify(reportRepository, never()).save(any(Report.class));
    }

    @Test
    void allowsReportingAnApprovedPublicGroupPost() {
        UUID postId = UUID.randomUUID();
        Group group = new Group();
        group.setId(UUID.randomUUID());
        Post post = new Post();
        post.setId(postId);
        post.setGroup(group);
        post.setAuthor(user("author@example.com", RoleName.USER));
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(reportRepository.save(any(Report.class))).thenAnswer(invocation -> {
            Report report = invocation.getArgument(0);
            report.setId(UUID.randomUUID());
            return report;
        });

        ReportResponse response = reportService.createReport(
                reporter.getEmail(), new ReportRequest(ReportTargetType.POST, postId, "A valid reason here"));

        assertEquals(postId, response.targetId());
    }

    @Test
    void rejectsPrivateGroupPostReportsFromNonMembersByUuid() {
        UUID postId = UUID.randomUUID();
        Group group = new Group();
        group.setId(UUID.randomUUID());
        group.setVisibility(GroupVisibility.PRIVATE);
        group.setOwner(user("owner@example.com", RoleName.USER));
        Post post = new Post();
        post.setId(postId);
        post.setGroup(group);
        post.setAuthor(user("author@example.com", RoleName.USER));
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(groupMemberRepository.existsById_GroupIdAndId_UserId(group.getId(), reporter.getId()))
                .thenReturn(false);

        assertThrows(ResponseStatusException.class, () -> reportService.createReport(
                reporter.getEmail(), new ReportRequest(ReportTargetType.POST, postId, "A valid reason here")));
        verify(reportRepository, never()).save(any(Report.class));
    }

    @Test
    void rejectsReportsForPendingGroupPostsByUuid() {
        UUID postId = UUID.randomUUID();
        Group group = new Group();
        group.setId(UUID.randomUUID());
        Post post = new Post();
        post.setId(postId);
        post.setGroup(group);
        post.setStatus(GroupPostStatus.PENDING);
        post.setAuthor(user("author@example.com", RoleName.USER));
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));

        assertThrows(ResponseStatusException.class, () -> reportService.createReport(
                reporter.getEmail(), new ReportRequest(ReportTargetType.POST, postId, "A valid reason here")));
        verify(reportRepository, never()).save(any(Report.class));
    }

    @Test
    void rejectsAnotherPendingReportForTheSameTarget() {
        UUID targetId = UUID.randomUUID();
        User target = user("target@example.com", RoleName.USER);
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(reportRepository.existsByReporter_IdAndTargetTypeAndTargetIdAndStatus(
                reporter.getId(), ReportTargetType.USER, targetId, ReportStatus.PENDING)).thenReturn(true);

        assertThrows(ResponseStatusException.class, () -> reportService.createReport(
                reporter.getEmail(), new ReportRequest(ReportTargetType.USER, targetId, "A valid reason here")));
        verify(reportRepository, never()).save(any(Report.class));
    }

    @Test
    void rejectsReasonsShorterThanTenCharactersAfterTrimming() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> reportService.createReport(
                reporter.getEmail(), new ReportRequest(ReportTargetType.USER, UUID.randomUUID(), "   too short   ")));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(reportRepository, never()).save(any(Report.class));
    }

    @Test
    void onlyAllowsReportingUserAccounts() {
        UUID targetId = UUID.randomUUID();
        User target = user("manager@example.com", RoleName.MANAGER);
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));

        assertThrows(ResponseStatusException.class, () -> reportService.createReport(
                reporter.getEmail(), new ReportRequest(ReportTargetType.USER, targetId, "A valid reason here")));
    }

    private User user(String email, RoleName roleName) {
        Role role = new Role();
        role.setName(roleName);
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setFullName("Otech user");
        user.setStatus(AccountStatus.ACTIVE);
        user.setRole(role);
        return user;
    }
}
