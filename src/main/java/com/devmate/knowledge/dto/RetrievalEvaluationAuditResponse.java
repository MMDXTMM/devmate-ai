package com.devmate.knowledge.dto;

import java.util.List;

/** Immutable snapshot of the expected answer and the executed retrieval environment. */
public record RetrievalEvaluationAuditResponse(
        String expectedFilePath,
        String expectedSymbolName,
        int tokenBudget,
        int usedTokens,
        String configVersion,
        String executedMode,
        String embeddingProvider,
        String embeddingModel,
        int candidateCount,
        boolean candidateLimitReached,
        boolean referenceLimitReached,
        int vectorCandidateCount,
        boolean vectorLimitReached,
        long elapsedMs,
        List<RetrievalEvaluationHitResponse> hits
) {
}
