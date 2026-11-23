import type { RetrievalEvaluationRun } from '../types/retrievalEvaluation'

/** Explicit allowlist: exports never inherit extra server fields or source excerpts. */
export function evaluationExportData(run: RetrievalEvaluationRun) {
  return {
    schemaVersion: 'retrieval-evaluation-v1',
    id: run.id, projectId: run.projectId, revision: run.revision,
    datasetVersion: run.datasetVersion, datasetFingerprint: run.datasetFingerprint ?? null,
    retrievalConfigVersion: run.retrievalConfigVersion, retrievalMode: run.retrievalMode, status: run.status,
    totalCases: run.totalCases, resolvedCases: run.resolvedCases,
    recallAtK: run.recallAtK, precisionAtK: run.precisionAtK,
    hitRateAtK: run.hitRateAtK, meanReciprocalRank: run.meanReciprocalRank,
    createdAt: run.createdAt, finishedAt: run.finishedAt,
    cases: run.cases.map(item => ({
      name: item.name, query: item.query, topK: item.topK, expectationResolved: item.expectationResolved,
      expectedCount: item.expectedCount, relevantRetrieved: item.relevantRetrieved,
      recallAtK: item.recallAtK, precisionAtK: item.precisionAtK, reciprocalRank: item.reciprocalRank,
      note: item.note,
      audit: item.audit ? {
        expectedFilePath: item.audit.expectedFilePath, expectedSymbolName: item.audit.expectedSymbolName,
        tokenBudget: item.audit.tokenBudget, usedTokens: item.audit.usedTokens,
        configVersion: item.audit.configVersion, executedMode: item.audit.executedMode,
        embeddingProvider: item.audit.embeddingProvider, embeddingModel: item.audit.embeddingModel,
        candidateCount: item.audit.candidateCount, candidateLimitReached: item.audit.candidateLimitReached,
        referenceLimitReached: item.audit.referenceLimitReached,
        vectorCandidateCount: item.audit.vectorCandidateCount, vectorLimitReached: item.audit.vectorLimitReached,
        elapsedMs: item.audit.elapsedMs,
        hits: item.audit.hits.map(hit => ({
          rank: hit.rank, chunkId: hit.chunkId, filePath: hit.filePath, symbolName: hit.symbolName,
          startLine: hit.startLine, endLine: hit.endLine, score: hit.score, relevant: hit.relevant,
        })),
      } : null,
    })),
  }
}

function md(value: unknown): string {
  return String(value ?? '—')
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/[\\`*_[\]{}()#!|]/g, '\\$&').replace(/\r?\n/g, '<br>')
}

export function evaluationMarkdown(run: RetrievalEvaluationRun): string {
  const data = evaluationExportData(run)
  const lines = [
    '# 检索评测记录', '',
    `- 记录：${md(data.id)}`,
    `- 评测集：${md(data.datasetVersion)}`,
    `- 题集 SHA-256：${md(data.datasetFingerprint)}`,
    `- 源码版本：${md(data.revision)}`,
    `- 模式 / 配置：${md(data.retrievalMode)} / ${md(data.retrievalConfigVersion)}`,
    `- 完成时间：${md(data.finishedAt)}`,
    `- 预期可解析：${data.resolvedCases} / ${data.totalCases}`,
    '', '| Recall@K | Precision@K | HitRate@K | MRR |', '| --- | --- | --- | --- |',
    `| ${data.recallAtK} | ${data.precisionAtK} | ${data.hitRateAtK} | ${data.meanReciprocalRank} |`, '',
    '仅评价检索定位；未解析题不进入均值。Precision 的分母为各题 K。检索耗时不含生成回答。',
    '对比时固定源码版本、题集指纹、K 和预算；LOCAL 哈希向量不能作为语义模型效果。', '',
  ]
  for (const item of data.cases) {
    lines.push(`## ${md(item.name)}`, '', `问题：${md(item.query)}`, '',
      `K=${item.topK}；预期片段 ${item.expectedCount}；相关命中 ${item.relevantRetrieved}；RR=${item.reciprocalRank}。`, '')
    if (!item.audit) { lines.push('历史记录缺少逐题证据快照。', ''); continue }
    const audit = item.audit
    lines.push(`预期：${md(audit.expectedFilePath)} / ${md(audit.expectedSymbolName)}`, '',
      `实际模式：${md(audit.executedMode)}；Token ${audit.usedTokens}/${audit.tokenBudget}；检索耗时 ${audit.elapsedMs} ms。`, '',
      `Embedding：${md(audit.embeddingProvider)} / ${md(audit.embeddingModel)}；配置：${md(audit.configVersion)}。`, '',
      `候选：${audit.candidateCount}；向量候选：${audit.vectorCandidateCount}；触及上限（候选/引用/向量）：${audit.candidateLimitReached}/${audit.referenceLimitReached}/${audit.vectorLimitReached}。`, '',
      '| 排名 | 文件 | 符号 | 行号 | chunkId | 得分 | 相关 |', '| --- | --- | --- | --- | --- | --- | --- |')
    for (const hit of audit.hits) lines.push(
      `| ${hit.rank} | ${md(hit.filePath)} | ${md(hit.symbolName)} | ${hit.startLine ?? '—'}–${hit.endLine ?? '—'} | ${md(hit.chunkId)} | ${hit.score} | ${hit.relevant ? '是' : '否'} |`,
    )
    if (item.note) lines.push('', md(item.note))
    lines.push('')
  }
  return lines.join('\n')
}

export function downloadEvaluation(run: RetrievalEvaluationRun, format: 'json' | 'md') {
  const content = format === 'json' ? JSON.stringify(evaluationExportData(run), null, 2) : evaluationMarkdown(run)
  const url = URL.createObjectURL(new Blob([content], { type: format === 'json' ? 'application/json' : 'text/markdown;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = `retrieval-evaluation-${run.id.replace(/[^A-Za-z0-9_-]/g, '')}.${format}`
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
