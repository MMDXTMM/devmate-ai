import { apiRequest } from './apiClient'
import type { RetrievalMode } from '../types/project'
import type { RetrievalEvaluationCase, RetrievalEvaluationCaseForm, RetrievalEvaluationRun } from '../types/retrievalEvaluation'

const root = (projectId: string) => `/api/projects/${encodeURIComponent(projectId)}/retrieval`
const query = (version: string) => new URLSearchParams({ datasetVersion: version }).toString()

export const retrievalEvaluationApi = {
  listCases(projectId: string, version: string): Promise<RetrievalEvaluationCase[]> {
    return apiRequest(`${root(projectId)}/evaluation-cases?${query(version)}`)
  },
  createCase(projectId: string, form: RetrievalEvaluationCaseForm): Promise<RetrievalEvaluationCase> {
    return apiRequest(`${root(projectId)}/evaluation-cases`, { method: 'POST', body: JSON.stringify(form) })
  },
  latest(projectId: string, version: string): Promise<RetrievalEvaluationRun> {
    return apiRequest(`${root(projectId)}/evaluation-runs/latest?${query(version)}`)
  },
  run(projectId: string, datasetVersion: string, retrievalMode: RetrievalMode, tokenBudget: number): Promise<RetrievalEvaluationRun> {
    return apiRequest(`${root(projectId)}/evaluation-runs`, {
      method: 'POST', body: JSON.stringify({ datasetVersion, retrievalMode, tokenBudget }),
    })
  },
}
