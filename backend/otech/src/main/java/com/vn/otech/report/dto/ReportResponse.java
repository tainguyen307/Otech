package com.vn.otech.report.dto;

import com.vn.otech.entity.ReportStatus;
import com.vn.otech.entity.ReportTargetType;
import java.time.LocalDateTime;
import java.util.UUID;

public record ReportResponse(
        UUID id,
        ReportTargetType targetType,
        UUID targetId,
        ReportStatus status,
        LocalDateTime createdAt) {
}
