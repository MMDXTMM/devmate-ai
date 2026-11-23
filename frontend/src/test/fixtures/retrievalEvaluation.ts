import type { RetrievalEvaluationCase, RetrievalEvaluationRun } from '../../types/retrievalEvaluation'

export const retrievalCase: RetrievalEvaluationCase = {
  id: '9007199254740993', datasetVersion: 'understanding-v1', name: '登录入口',
  query: '用户在哪里登录？', expectedFilePath: 'src/login.ts', topK: 3, enabled: true,
}

export function retrievalRunFixture(): RetrievalEvaluationRun {
  return {
    id: '9007199254740994', projectId: '1', revision: 'a'.repeat(40),
    datasetVersion: 'understanding-v1', datasetFingerprint: 'f'.repeat(64),
    retrievalConfigVersion: 'lexical-graph-v3', retrievalMode: 'LEXICAL', status: 'SUCCEEDED',
    totalCases: 1, resolvedCases: 1, recallAtK: 1, precisionAtK: 0.333333,
    hitRateAtK: 1, meanReciprocalRank: 1, createdAt: '2026-11-23T10:00:00',
    finishedAt: '2026-11-23T10:00:01', cases: [{
      name: retrievalCase.name, query: retrievalCase.query, topK: 3, expectationResolved: true,
      expectedCount: 1, relevantRetrieved: 1, recallAtK: 1, precisionAtK: 0.333333, reciprocalRank: 1,
      audit: {
        expectedFilePath: 'src/login.ts', tokenBudget: 4000, usedTokens: 120,
        configVersion: 'lexical-graph-v3', executedMode: 'LEXICAL', candidateCount: 4,
        candidateLimitReached: false, referenceLimitReached: false,
        vectorCandidateCount: 0, vectorLimitReached: false, elapsedMs: 8,
        hits: [{ rank: 1, chunkId: '9007199254740995', filePath: 'src/login.ts',
          symbolName: 'login', startLine: 4, endLine: 10, score: 12, relevant: true }],
      },
    }],
  }
}
