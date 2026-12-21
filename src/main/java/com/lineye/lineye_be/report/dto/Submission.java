package com.lineye.lineye_be.report.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 제출본 한 건 (report_submission + 검토자 이름). 검토 전이면 decision·reviewed* 가 비어 있다
@Getter
@Setter
public class Submission {
    private Long id;
    private int submittedVersion;
    private OffsetDateTime submittedAt;
    private ReviewDecision decision;
    private String comment;
    private Long reviewedBy;
    private String reviewerName;
    private OffsetDateTime reviewedAt;
}