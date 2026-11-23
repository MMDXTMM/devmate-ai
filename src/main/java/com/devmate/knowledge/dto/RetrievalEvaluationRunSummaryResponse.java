package com.devmate.knowledge.dto;

import com.devmate.knowledge.entity.RetrievalEvaluationRun;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record RetrievalEvaluationRunSummaryResponse(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String revision,
        String retrievalConfigVersion,
        String retrievalMode,
        String status,
        int totalCases,
        int resolvedCases,
        double recallAtK,
        double precisionAtK,
        double hitRateAtK,
        double meanReciprocalRank,
        LocalDateTime createdAt,
        LocalDateTime finishedAt
) {
    public static RetrievalEvaluationRunSummaryResponse from(RetrievalEvaluationRun run) {
        return new RetrievalEvaluationRunSummaryResponse(
                run.getId(), run.getRevision(), run.getRetrievalConfigVersion(), run.getRetrievalMode(),
                run.getStatus(), run.getTotalCases(), run.getResolvedCases(),
                run.getRecallAtK().doubleValue(), run.getPrecisionAtK().doubleValue(),
                run.getHitRateAtK().doubleValue(), run.getMeanReciprocalRank().doubleValue(),
                run.getCreatedAt(), run.getFinishedAt());
    }
}
