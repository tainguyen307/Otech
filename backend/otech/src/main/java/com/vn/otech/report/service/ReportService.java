package com.vn.otech.report.service;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.Group;
import com.vn.otech.entity.GroupPostStatus;
import com.vn.otech.entity.GroupVisibility;
import com.vn.otech.entity.Post;
import com.vn.otech.entity.Product;
import com.vn.otech.entity.ProductStatus;
import com.vn.otech.entity.Report;
import com.vn.otech.entity.ReportStatus;
import com.vn.otech.entity.ReportTargetType;
import com.vn.otech.entity.RoleName;
import com.vn.otech.entity.User;
import com.vn.otech.group.repository.GroupRepository;
import com.vn.otech.group.repository.GroupMemberRepository;
import com.vn.otech.market.repository.ProductRepository;
import com.vn.otech.post.repository.PostRepository;
import com.vn.otech.report.dto.ReportRequest;
import com.vn.otech.report.dto.ReportResponse;
import com.vn.otech.report.repository.ReportRepository;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ReportService {
    private static final int MIN_REASON_LENGTH = 10;

    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final PostRepository postRepository;
    private final GroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;

    public ReportService(
            ReportRepository reportRepository,
            UserRepository userRepository,
            ProductRepository productRepository,
            PostRepository postRepository,
            GroupRepository groupRepository,
            GroupMemberRepository groupMemberRepository) {
        this.reportRepository = reportRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.postRepository = postRepository;
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
    }

    @Transactional
    public ReportResponse createReport(String reporterEmail, ReportRequest request) {
        User reporter = userRepository.findByEmailIgnoreCase(reporterEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        reporter = userRepository.findByIdForUpdate(reporter.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (reporter.getStatus() != AccountStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Your account is not active");
        }

        String reason = request.reason().trim();
        if (reason.length() < MIN_REASON_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reason must be at least 10 characters");
        }

        validateTarget(request.targetType(), request.targetId(), reporter);
        if (reportRepository.existsByReporter_IdAndTargetTypeAndTargetIdAndStatus(
                reporter.getId(), request.targetType(), request.targetId(), ReportStatus.PENDING)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have a pending report for this target");
        }

        Report report = new Report();
        report.setReporter(reporter);
        report.setTargetType(request.targetType());
        report.setTargetId(request.targetId());
        report.setReason(reason);
        report.setStatus(ReportStatus.PENDING);
        return toResponse(reportRepository.save(report));
    }

    private void validateTarget(ReportTargetType targetType, UUID targetId, User reporter) {
        switch (targetType) {
            case USER -> {
                User target = userRepository.findById(targetId)
                        .orElseThrow(() -> notFound("User"));
                if (target.getStatus() != AccountStatus.ACTIVE || target.getRole().getName() != RoleName.USER) {
                    throw notFound("User");
                }
                rejectOwnTarget(target.getId(), reporter, "You cannot report your own account");
            }
            case PRODUCT -> {
                Product target = productRepository.findById(targetId)
                        .orElseThrow(() -> notFound("Product"));
                if (target.getStatus() == ProductStatus.HIDDEN) {
                    throw notFound("Product");
                }
                if (target.getSeller() != null) {
                    rejectOwnTarget(target.getSeller().getId(), reporter, "You cannot report your own product");
                }
            }
            case POST -> {
                Post target = postRepository.findById(targetId)
                        .orElseThrow(() -> notFound("Post"));
                if (target.isHidden()) {
                    throw notFound("Post");
                }
                Group group = target.getGroup();
                if (group != null) {
                    if (group.isHidden() || target.getStatus() != GroupPostStatus.APPROVED) {
                        throw notFound("Post");
                    }
                    boolean owner = group.getOwner() != null
                            && group.getOwner().getId().equals(reporter.getId());
                    boolean member = groupMemberRepository
                            .existsById_GroupIdAndId_UserId(group.getId(), reporter.getId());
                    if (group.getVisibility() == GroupVisibility.PRIVATE && !owner && !member) {
                        throw notFound("Post");
                    }
                }
                if (target.getAuthor() != null) {
                    rejectOwnTarget(target.getAuthor().getId(), reporter, "You cannot report your own post");
                }
            }
            case GROUP -> {
                Group target = groupRepository.findById(targetId)
                        .orElseThrow(() -> notFound("Group"));
                if (target.isHidden()) {
                    throw notFound("Group");
                }
                if (target.getOwner() != null) {
                    rejectOwnTarget(target.getOwner().getId(), reporter, "You cannot report your own group");
                }
            }
        }
    }

    private void rejectOwnTarget(UUID targetUserId, User reporter, String message) {
        if (reporter.getId().equals(targetUserId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, message);
        }
    }

    private ReportResponse toResponse(Report report) {
        return new ReportResponse(
                report.getId(),
                report.getTargetType(),
                report.getTargetId(),
                report.getStatus(),
                report.getCreatedAt());
    }

    private ResponseStatusException notFound(String targetName) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, targetName + " not found");
    }
}
