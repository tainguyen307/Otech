package com.vn.otech.report.repository;

import com.vn.otech.entity.Report;
import com.vn.otech.entity.ReportStatus;
import com.vn.otech.entity.ReportTargetType;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<Report, UUID> {
    boolean existsByReporter_IdAndTargetTypeAndTargetIdAndStatus(
            UUID reporterId, ReportTargetType targetType, UUID targetId, ReportStatus status);
}
