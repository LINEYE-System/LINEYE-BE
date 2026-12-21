package com.lineye.lineye_be.product.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 모의 외부 검사 한 건 (inspection + 검사자 이름)
@Getter
@Setter
public class Inspection {
    private Long id;
    private String productId;
    private String result;
    private String note;
    private Long inspectorId;
    private String inspectorName;
    private OffsetDateTime inspectedAt;
}