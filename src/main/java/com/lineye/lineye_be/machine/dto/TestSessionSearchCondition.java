package com.lineye.lineye_be.machine.dto;

import jakarta.validation.constraints.Positive;

public record TestSessionSearchCondition(@Positive Long alertId) {
}
