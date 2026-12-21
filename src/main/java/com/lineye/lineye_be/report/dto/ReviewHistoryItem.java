package com.lineye.lineye_be.report.dto;

import java.time.OffsetDateTime;

// A19 reviews[] 한 칸: 제출 1번과 그 검토 결과. 검토 대기면 decision 부터 null
public record ReviewHistoryItem(int submittedVersion, OffsetDateTime submittedAt,
                                ReviewDecision decision, String comment,
                                String reviewerId, String reviewerName, OffsetDateTime reviewedAt) {

    public static ReviewHistoryItem from(Submission s) {
        return new ReviewHistoryItem(s.getSubmittedVersion(), s.getSubmittedAt(), s.getDecision(), s.getComment(),
                s.getReviewedBy() == null ? null : String.valueOf(s.getReviewedBy()), s.getReviewerName(),
                s.getReviewedAt());
    }
}