package com.devmate.knowledge.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;

/** Evaluation evidence contains locations and rankings, never source excerpts. */
public record RetrievalEvaluationHitResponse(
        int rank,
        @Schema(type = "string") @JsonSerialize(using = ToStringSerializer.class) Long chunkId,
        String filePath,
        String symbolName,
        Integer startLine,
        Integer endLine,
        double score,
        boolean relevant
) {
}
