import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import RetrievalEvaluationModal from './RetrievalEvaluationModal.vue'
import { retrievalEvaluationApi as api } from '../services/retrievalEvaluationApi'
import { ApiError } from '../services/apiClient'
import { retrievalCase, retrievalRunFixture } from '../test/fixtures/retrievalEvaluation'
import type { RetrievalEvaluationRun } from '../types/retrievalEvaluation'

let wrapper: VueWrapper | undefined
function mountModal() {
  wrapper = mount(RetrievalEvaluationModal, { props: { open: true, projectId: '1', projectName: 'demo' } })
  return wrapper
}
beforeEach(() => {
  vi.spyOn(api, 'listCases').mockResolvedValue([])
  vi.spyOn(api, 'latest').mockRejectedValue(new ApiError('无历史', 40400, 404))
})
afterEach(() => { wrapper?.unmount(); wrapper = undefined })

describe('RetrievalEvaluationModal', () => {
  it('treats no history as empty state, saves a case and runs with an explicit budget', async () => {
    const create = vi.spyOn(api, 'createCase').mockResolvedValue(retrievalCase)
    const run = vi.spyOn(api, 'run').mockResolvedValue(retrievalRunFixture())
    const view = mountModal()
    await flushPromises()
    expect(view.find('[role="alert"]').exists()).toBe(false)
    expect(view.text()).toContain('还没有用例')
    await view.get('[data-testid="case-name"]').setValue('登录入口')
    await view.get('[data-testid="case-query"]').setValue('用户在哪里登录？')
    await view.get('[data-testid="case-path"]').setValue('src/login.ts')
    await view.get('.case-form').trigger('submit')
    await flushPromises()
    expect(create).toHaveBeenCalledWith('1', expect.objectContaining({ datasetVersion: 'understanding-v1', expectedFilePath: 'src/login.ts' }))
    expect(view.get('.case-editor').attributes('open')).toBeDefined()
    await view.get('[data-testid="token-budget"]').setValue('500')
    await view.get('.run-row').trigger('submit')
    await flushPromises()
    expect(run).toHaveBeenCalledWith('1', 'understanding-v1', 'LEXICAL', 500)
    expect(view.get('.results').text()).toContain('src/login.ts')
    expect(view.get('.results').text()).toContain('120/4000') // Displays the saved run, not the form's 500.
    expect(view.get('.results').text()).toContain('0.333')
    expect(view.get('table').text()).toContain('#1')
  })

  it('keeps saved results when a run fails and prevents duplicate submission', async () => {
    vi.mocked(api.listCases).mockResolvedValue([retrievalCase])
    vi.mocked(api.latest).mockResolvedValue(retrievalRunFixture())
    let rejectRun!: (reason: Error) => void
    const run = vi.spyOn(api, 'run').mockReturnValue(new Promise((_, reject) => { rejectRun = reject }))
    const view = mountModal()
    await flushPromises()
    await view.get('.run-row').trigger('submit')
    await view.get('.run-row').trigger('submit')
    expect(run).toHaveBeenCalledTimes(1)
    rejectRun(new ApiError('所选检索模式未就绪', 40000))
    await flushPromises()
    expect(view.get('[role="alert"]').text()).toContain('未就绪')
    expect(view.find('.results').exists()).toBe(true)
    expect(view.get('.run-row button').attributes('disabled')).toBeUndefined()
  })

  it('ignores a completed run after closing or changing projects', async () => {
    vi.mocked(api.listCases).mockResolvedValue([retrievalCase])
    let finish!: (run: RetrievalEvaluationRun) => void
    vi.spyOn(api, 'run').mockReturnValue(new Promise(resolve => { finish = resolve }))
    const view = mountModal()
    await flushPromises()
    await view.get('.run-row').trigger('submit')
    await view.setProps({ open: false })
    await view.setProps({ open: true, projectId: '2' })
    await flushPromises()
    finish(retrievalRunFixture())
    await flushPromises()
    expect(view.find('.results').exists()).toBe(false)
    expect(api.listCases).toHaveBeenLastCalledWith('2', 'understanding-v1')
  })

  it('clears old dataset results immediately and rejects invalid budgets locally', async () => {
    vi.mocked(api.listCases).mockResolvedValue([retrievalCase])
    vi.mocked(api.latest).mockResolvedValue(retrievalRunFixture())
    const run = vi.spyOn(api, 'run')
    const view = mountModal()
    await flushPromises()
    await view.get('[data-testid="token-budget"]').setValue('99')
    await view.get('.run-row').trigger('submit')
    expect(run).not.toHaveBeenCalled()
    expect(view.get('[role="alert"]').text()).toContain('100到12000')
    await view.get('[data-testid="dataset-version"]').setValue('new-v2')
    expect(view.find('.results').exists()).toBe(false)
    expect(view.find('.run-row').exists()).toBe(false)
    expect(view.text()).toContain('读取 / 新建题集')
  })

  it('explains legacy results and emits close on Escape', async () => {
    const old = retrievalRunFixture()
    old.cases[0]!.audit = null; old.datasetFingerprint = null
    vi.mocked(api.latest).mockResolvedValue(old)
    const view = mountModal()
    await flushPromises()
    expect(view.text()).toContain('历史记录缺少逐题证据快照')
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
    expect(view.emitted('close')).toHaveLength(1)
  })
})
