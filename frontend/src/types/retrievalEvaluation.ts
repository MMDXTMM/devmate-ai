import type { RetrievalMode } from './project'

export interface RetrievalEvaluationCaseForm {
  datasetVersion: string
  name: string
  query: string
  expectedFilePath: string
  expectedSymbolName?: string
  topK: number
}

export interface RetrievalEvaluationCase extends RetrievalEvaluationCaseForm {
  id: string
  enabled: boolean
}

export interface RetrievalEvaluationHit {
  rank: number
  chunkId: string
  filePath: string
  symbolName?: string | null
  startLine?: number | null
  endLine?: number | null
  score: number
  relevant: boolean
}

export interface RetrievalEvaluationAudit {
  expectedFilePath: string
  expectedSymbolName?: string | null
  tokenBudget: number
  usedTokens: number
  configVersion: string
  executedMode: RetrievalMode | 'NOT_RUN'
  embeddingProvider?: string | null
  embeddingModel?: string | null
  candidateCount: number
  candidateLimitReached: boolean
  referenceLimitReached: boolean
  vectorCandidateCount: number
  vectorLimitReached: boolean
  elapsedMs: number
  hits: RetrievalEvaluationHit[]
}

export interface RetrievalEvaluationCaseResult {
  name: string
  query: string
  topK: number
  expectationResolved: boolean
  expectedCount: number
  relevantRetrieved: number
  recallAtK: number
  precisionAtK: number
  reciprocalRank: number
  note?: string | null
  audit?: RetrievalEvaluationAudit | null
}

export interface RetrievalEvaluationRun {
  id: string
  projectId: string
  revision: string
  datasetVersion: string
  retrievalConfigVersion: string
  retrievalMode: RetrievalMode
  status: string
  totalCases: number
  resolvedCases: number
  recallAtK: number
  precisionAtK: number
  hitRateAtK: number
  meanReciprocalRank: number
  createdAt: string
  finishedAt?: string | null
  cases: RetrievalEvaluationCaseResult[]
  datasetFingerprint?: string | null
}

export type RetrievalEvaluationRunSummary = Omit<RetrievalEvaluationRun, 'projectId' | 'datasetVersion' | 'cases' | 'datasetFingerprint'>

export interface RetrievalEvaluationHistory {
  page: number
  size: number
  total: number
  pages: number
  items: RetrievalEvaluationRunSummary[]
}
