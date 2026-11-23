import { describe, expect, it } from 'vitest'
import { evaluationExportData, evaluationMarkdown } from './retrievalEvaluationExport'
import { retrievalRunFixture } from '../test/fixtures/retrievalEvaluation'

describe('retrieval evaluation export', () => {
  it('exports saved evidence and string IDs while dropping unknown sensitive fields', () => {
    const run = retrievalRunFixture()
    Object.assign(run, { apiKey: 'secret-key' })
    Object.assign(run.cases[0]!.audit!.hits[0]!, { excerpt: 'private-source-code' })
    const json = JSON.stringify(evaluationExportData(run))
    expect(json).toContain('"chunkId":"9007199254740995"')
    expect(json).not.toMatch(/secret-key|apiKey|excerpt|private-source-code/)
    const markdown = evaluationMarkdown(run)
    expect(markdown).toContain('120/4000')
    expect(markdown).toContain('src/login.ts')
    expect(markdown).toContain('哈希向量')
  })
  it('escapes user controlled Markdown and does not invent historical evidence', () => {
    const run = retrievalRunFixture()
    run.cases[0]!.name = '<script>alert(1)</script> | [点我](https://example.com)\n# heading'
    run.cases[0]!.audit = null
    run.datasetFingerprint = null
    const markdown = evaluationMarkdown(run)
    expect(markdown).not.toContain('<script>')
    expect(markdown).not.toContain('[点我](https://example.com)')
    expect(markdown).toContain('\\|')
    expect(markdown).toContain('历史记录缺少逐题证据快照')
    expect(evaluationExportData(run).cases[0]!.audit).toBeNull()
  })
})
