package com.lineye.lineye_be.product.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 제품의 작업에서 난 경보 한 건. metrics는 "A,B" 글자로 받아 배열로 바꾼다
@Getter
@Setter
public class ProductAlert {
    private Long id;
    private Long incidentId;
    private String runId;
    private String type;
    private String metrics;
    private OffsetDateTime occurredAt;
}