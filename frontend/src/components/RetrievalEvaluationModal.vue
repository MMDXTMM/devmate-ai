<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useModalFocus } from '../composables/useModalFocus'
import { ApiError } from '../services/apiClient'
import { retrievalEvaluationApi as api } from '../services/retrievalEvaluationApi'
import type { RetrievalMode } from '../types/project'
import type { RetrievalEvaluationCase, RetrievalEvaluationRun, RetrievalEvaluationHistory } from '../types/retrievalEvaluation'
import { downloadEvaluation } from '../utils/retrievalEvaluationExport'

const props = defineProps<{ open: boolean; projectId?: string; projectName?: string }>()
const emit = defineEmits<{ close: [] }>()
const dialogRef = useModalFocus(() => props.open, () => emit('close'))
const datasetVersion = ref('understanding-v1')
const loadedVersion = ref('')
const caseEditorOpen = ref(true)
const cases = ref<RetrievalEvaluationCase[]>([])
const result = ref<RetrievalEvaluationRun | null>(null)
const history = ref<RetrievalEvaluationHistory | null>(null)
const mode = ref<RetrievalMode>('LEXICAL')
const tokenBudget = ref(4000)
const loading = ref(false)
const saving = ref(false)
const running = ref(false)
const errorMessage = ref('')
const successMessage = ref('')
const form = reactive({ name: '', query: '', expectedFilePath: '', expectedSymbolName: '', topK: 5 })
const busy = computed(() => loading.value || saving.value || running.value)
const ready = computed(() => !!loadedVersion.value && loadedVersion.value === datasetVersion.value.trim())
let epoch = 0
onBeforeUnmount(() => { epoch++ })
function current(ticket: number) { return props.open && ticket === epoch }
function message(error: unknown, fallback: string) { return error instanceof ApiError ? error.message : fallback }
function clearDataset() {
  epoch++
  cases.value = []; result.value = null; history.value = null; loadedVersion.value = ''
  loading.value = false; saving.value = false; running.value = false
  errorMessage.value = ''; successMessage.value = ''
}
async function loadDataset() {
  if (!props.projectId || !props.open || busy.value) return
  const version = datasetVersion.value.trim()
  if (!version) { errorMessage.value = '请先输入评测集版本'; return }
  clearDataset()
  const ticket = epoch
  loading.value = true
  try {
    const [items, latest, savedHistory] = await Promise.all([
      api.listCases(props.projectId, version),
      api.latest(props.projectId, version).catch(error => {
        if (error instanceof ApiError && error.code === 40400) return null
        throw error
      }),
      api.history(props.projectId, version),
    ])
    if (!current(ticket)) return
    cases.value = items; result.value = latest; history.value = savedHistory; loadedVersion.value = version
    caseEditorOpen.value = items.length === 0
  } catch (error) {
    if (current(ticket)) errorMessage.value = message(error, '读取检索评测失败，请重试')
  } finally { if (current(ticket)) loading.value = false }
}
async function loadHistory(page: number) {
  if (!props.projectId || !ready.value || busy.value) return
  const ticket = epoch
  loading.value = true; errorMessage.value = ''
  try {
    const saved = await api.history(props.projectId, loadedVersion.value, page)
    if (current(ticket)) history.value = saved
  } catch (error) {
    if (current(ticket)) errorMessage.value = message(error, '读取历史失败，请重试')
  } finally { if (current(ticket)) loading.value = false }
}
async function selectRun(runId: string) {
  if (!props.projectId || !ready.value || busy.value || result.value?.id === runId) return
  const ticket = epoch
  loading.value = true; errorMessage.value = ''; successMessage.value = ''
  try {
    const saved = await api.detail(props.projectId, runId)
    if (current(ticket)) result.value = saved
  } catch (error) {
    if (current(ticket)) errorMessage.value = message(error, '读取评测快照失败，当前结果已保留')
  } finally { if (current(ticket)) loading.value = false }
}
async function saveCase() {
  if (!props.projectId || !ready.value || busy.value) return
  if (!form.name.trim() || !form.query.trim() || !form.expectedFilePath.trim()) {
    errorMessage.value = '请填写用例名称、问题和预期文件路径'; return
  }
  const ticket = epoch
  saving.value = true; errorMessage.value = ''; successMessage.value = ''
  try {
    const item = await api.createCase(props.projectId, {
      datasetVersion: loadedVersion.value, name: form.name.trim(), query: form.query.trim(),
      expectedFilePath: form.expectedFilePath.trim(), expectedSymbolName: form.expectedSymbolName.trim() || undefined,
      topK: form.topK,
    })
    if (!current(ticket)) return
    cases.value.push(item)
    Object.assign(form, { name: '', query: '', expectedFilePath: '', expectedSymbolName: '' })
    successMessage.value = '用例已保存。历史结果保持原样，重新运行后才会包含新题。'
  } catch (error) {
    if (current(ticket)) errorMessage.value = message(error, '保存用例失败')
  } finally { if (current(ticket)) saving.value = false }
}
async function runEvaluation() {
  if (!props.projectId || !ready.value || !cases.value.length || busy.value) return
  if (!Number.isInteger(tokenBudget.value) || tokenBudget.value < 100 || tokenBudget.value > 12000) {
    errorMessage.value = 'Token预算需为100到12000的整数'; return
  }
  const ticket = epoch
  running.value = true; errorMessage.value = ''; successMessage.value = ''
  try {
    const run = await api.run(props.projectId, loadedVersion.value, mode.value, tokenBudget.value)
    if (!current(ticket)) return
    result.value = run; successMessage.value = '检索评测完成，结果已保存。'
    try {
      const saved = await api.history(props.projectId, loadedVersion.value)
      if (current(ticket)) history.value = saved
    } catch {
      if (current(ticket)) errorMessage.value = '本次评测已保存，历史列表刷新失败，可重新读取题集。'
    }
  } catch (error) {
    if (current(ticket)) errorMessage.value = message(error, '执行失败，请检查源码索引和所选模式是否就绪')
  } finally { if (current(ticket)) running.value = false }
}
watch(datasetVersion, clearDataset, { flush: 'sync' })
watch(() => [props.open, props.projectId] as const, ([open]) => {
  clearDataset()
  Object.assign(form, { name: '', query: '', expectedFilePath: '', expectedSymbolName: '', topK: 5 })
  if (open) void loadDataset()
}, { immediate: true })
const metrics = computed(() => result.value ? [
  { label: 'Recall@K', value: result.value.recallAtK, hint: '预期片段找回了多少' },
  { label: 'Precision@K', value: result.value.precisionAtK, hint: '前 K 个名额里有多少相关片段' },
  { label: 'HitRate@K', value: result.value.hitRateAtK, hint: '有多少题至少命中一次' },
  { label: 'MRR', value: result.value.meanReciprocalRank, hint: '首个相关结果排得是否靠前' },
] : [])
</script>

<template>
  <div v-if="open" class="modal-backdrop" @click.self="emit('close')">
    <section :ref="dialogRef" class="modal retrieval-evaluation" role="dialog" aria-modal="true" aria-labelledby="retrieval-evaluation-title" tabindex="-1">
      <header class="modal-header">
        <div><p class="eyebrow">检索效果 · 实验记录</p><h2 id="retrieval-evaluation-title">{{ projectName }} · 检索评测</h2></div>
        <button type="button" class="icon-button" aria-label="关闭检索评测" @click="emit('close')">×</button>
      </header>
      <div class="evaluation-content">
        <p class="intro">检验“问一个问题，能否找到正确的代码”。先人工确定预期文件，再运行检索，查看排名和分数。支持已索引的各类项目。</p>
        <p v-if="errorMessage" class="notice error" role="alert">{{ errorMessage }}</p>
        <p v-if="successMessage" class="notice success" role="status">{{ successMessage }}</p>
        <form class="dataset-row" @submit.prevent="loadDataset">
          <label>评测集版本<input v-model="datasetVersion" data-testid="dataset-version" maxlength="64" required :disabled="busy" /></label>
          <button type="submit" class="button secondary" :disabled="busy">{{ loading ? '读取中…' : '读取 / 新建题集' }}</button>
        </form>
        <p v-if="!ready && !loading" class="muted">输入一个版本名称后点击“读取 / 新建题集”。修改题目时请使用新版本，便于对照。</p>
        <template v-if="ready">
          <details class="case-editor" :open="caseEditorOpen" @toggle="caseEditorOpen = ($event.target as HTMLDetailsElement).open">
            <summary>1. 准备问题和标准答案 · 已有 {{ cases.length }} 题</summary>
            <p class="muted">从“项目结构”复制仓库内相对路径。符号名可留空；填写时须与索引中的完整符号名一致。路径不存在的题会标记为未解析。</p>
            <form class="case-form" @submit.prevent="saveCase">
              <label>用例名称<input v-model="form.name" data-testid="case-name" required maxlength="100" :disabled="busy" placeholder="例如：登录入口" /></label>
              <label>最多返回几个片段（K）<input v-model.number="form.topK" type="number" min="1" max="20" required :disabled="busy" /></label>
              <label class="full">要问的问题<textarea v-model="form.query" data-testid="case-query" required maxlength="500" :disabled="busy" placeholder="例如：用户在哪里提交登录请求？" /></label>
              <label class="full">预期文件路径<input v-model="form.expectedFilePath" data-testid="case-path" required maxlength="1000" :disabled="busy" placeholder="例如：src/auth/login.ts" /></label>
              <label class="full">预期符号名（可选）<input v-model="form.expectedSymbolName" maxlength="500" :disabled="busy" placeholder="留空表示这个文件中的所有索引片段均相关" /></label>
              <button type="submit" class="button secondary" :disabled="busy">{{ saving ? '保存中…' : '保存用例' }}</button>
            </form>
            <ul v-if="cases.length" class="case-list"><li v-for="item in cases" :key="item.id"><b>{{ item.name }}</b><span>K={{ item.topK }} · {{ item.expectedFilePath }}</span><small>{{ item.query }}</small></li></ul>
          </details>
          <section class="run-section">
            <h3>2. 固定条件，运行检索</h3>
            <form class="run-row" @submit.prevent="runEvaluation">
              <label>检索模式<select v-model="mode" :disabled="busy"><option value="LEXICAL">关键词与代码关系（LEXICAL）</option><option value="HYBRID">混合检索（HYBRID）</option><option value="VECTOR">向量检索（VECTOR）</option></select></label>
              <label>每题 Token 预算<input v-model.number="tokenBudget" data-testid="token-budget" type="number" min="100" max="12000" required :disabled="busy" /></label>
              <button type="submit" class="button primary" :disabled="busy || !cases.length">{{ running ? '评测中…' : '运行检索评测' }}</button>
            </form>
            <p class="muted">LEXICAL 不调用模型。向量或混合模式需先建立对应索引，可能调用 Embedding API。LOCAL 使用哈希向量，不能代表语义模型效果。</p>
            <p v-if="!cases.length" class="empty-state">还没有用例，请先保存至少一个问题及预期文件。</p>
          </section>
        </template>
        <section v-if="ready && history" class="history-section">
          <h3>3. 选择已保存的实验</h3>
          <p class="muted">共 {{ history.total }} 次。选择一行查看当时的题目和结果，再导出进行对照。</p>
          <p v-if="!history.items.length" class="muted">暂无已保存的评测。</p>
          <ul class="history-list"><li v-for="item in history.items" :key="item.id">
            <button type="button" :disabled="busy" :aria-pressed="result?.id === item.id" :data-run-id="item.id" @click="selectRun(item.id)">
              <span>{{ item.retrievalMode }} · {{ item.createdAt }}<small>{{ item.revision.slice(0, 12) }} · 有效 {{ item.resolvedCases }}/{{ item.totalCases }} 题 · MRR {{ item.meanReciprocalRank.toFixed(3) }}</small></span>
              <b>{{ result?.id === item.id ? '正在查看' : '查看快照' }}</b>
            </button>
          </li></ul>
          <div v-if="history.pages > 1" class="history-pagination"><button type="button" class="button secondary" :disabled="busy || history.page <= 1" @click="loadHistory(history.page - 1)">上一页</button><span>{{ history.page }} / {{ history.pages }}</span><button type="button" class="button secondary" :disabled="busy || history.page >= history.pages" @click="loadHistory(history.page + 1)">下一页</button></div>
        </section>
        <section v-if="result" class="results" data-testid="evaluation-result">
          <div class="result-heading"><h3>已选择的评测快照</h3><div><button class="button secondary" type="button" @click="downloadEvaluation(result, 'json')">导出 JSON</button><button class="button secondary" type="button" @click="downloadEvaluation(result, 'md')">导出 Markdown</button></div></div>
          <p class="muted">以下来自这次运行的快照，可能与上面的当前题集或设置不同。</p>
          <div class="run-meta"><span>实际模式：{{ result.retrievalMode }}</span><span>预期可解析：{{ result.resolvedCases }} / {{ result.totalCases }} 题</span><span>配置：{{ result.retrievalConfigVersion }}</span><span>完成时间：{{ result.finishedAt || result.createdAt }}</span></div>
          <p class="version-line">源码版本 <code>{{ result.revision }}</code><br>题集 SHA-256 <code>{{ result.datasetFingerprint || '历史记录缺少预期答案快照' }}</code></p>
          <div class="metric-grid"><article v-for="metric in metrics" :key="metric.label"><small>{{ metric.label }}</small><strong>{{ metric.value.toFixed(3) }}</strong><span>{{ metric.hint }}</span></article></div>
          <p class="muted">均值只计算预期可解析的题。Precision 分母为 K，即使返回不足 K 条。分数评价代码定位，不能证明回答正确或初学者理解更快。</p>
          <details v-for="(item, index) in result.cases" :key="index" class="case-result">
            <summary>{{ item.name }} · {{ item.expectationResolved ? `相关命中 ${item.relevantRetrieved}/${item.expectedCount} · RR ${item.reciprocalRank.toFixed(3)}` : '预期未解析，不进入均值' }}</summary>
            <p>{{ item.query }} · K={{ item.topK }}</p>
            <template v-if="item.audit">
              <p class="path">预期：{{ item.audit.expectedFilePath }} <span v-if="item.audit.expectedSymbolName"> · {{ item.audit.expectedSymbolName }}</span></p>
              <p class="muted">实际模式 {{ item.audit.executedMode }} · Token {{ item.audit.usedTokens }}/{{ item.audit.tokenBudget }} · 检索 {{ item.audit.elapsedMs }} ms<br>Embedding：{{ item.audit.embeddingProvider || '未使用' }} / {{ item.audit.embeddingModel || '—' }} · 候选 {{ item.audit.candidateCount }} · 向量候选 {{ item.audit.vectorCandidateCount }}</p>
              <p v-if="item.audit.candidateLimitReached || item.audit.referenceLimitReached || item.audit.vectorLimitReached" class="notice warning">本题触及候选、引用或向量扫描上限，结果覆盖受限，请在实验中记录。</p>
              <div v-if="item.audit.hits.length" class="hit-table"><table><thead><tr><th>排名</th><th>实际返回的代码位置</th><th>相关</th></tr></thead><tbody><tr v-for="hit in item.audit.hits" :key="hit.rank"><td>#{{ hit.rank }}</td><td>{{ hit.filePath }}<small>{{ hit.symbolName || '文件片段' }} · {{ hit.startLine ?? '—' }}–{{ hit.endLine ?? '—' }} 行</small></td><td>{{ hit.relevant ? '是' : '否' }}</td></tr></tbody></table></div>
              <p v-else class="muted">本题没有返回片段。</p>
            </template>
            <p v-else class="notice warning">历史记录缺少逐题证据快照；重新运行可保存新格式。</p>
            <p v-if="item.note" class="muted">{{ item.note }}</p>
          </details>
          <p class="muted export-hint">导出包含问题、文件路径和符号名，请按项目资料处理。对比不同模式时，固定源码版本、题集指纹、K 和预算。</p>
        </section>
      </div>
    </section>
  </div>
</template>

<style scoped>
.retrieval-evaluation { width: min(960px, 100%); color: #263e36; }
.modal-header { gap: 16px; }
.eyebrow { margin: 0 0 8px; color: #608273; font-size: 12px; }
.evaluation-content { padding: 20px 26px 28px; }
.intro { margin: 0 0 20px; line-height: 1.8; }
.muted { color: #677b72; font-size: 13px; line-height: 1.8; }
.notice { margin: 12px 0; }
.dataset-row, .run-row { display: flex; align-items: end; flex-wrap: wrap; gap: 12px; }
label { display: grid; gap: 7px; font-size: 13px; font-weight: 600; min-width: 0; }
input, select, textarea { width: 100%; min-width: 0; border: 1px solid #cedbd3; padding: 10px 12px; border-radius: 9px; background: #fff; color: #263e36; font: inherit; }
textarea { min-height: 72px; resize: vertical; }
.dataset-row label { flex: 1; min-width: 180px; }
.case-editor, .run-section, .results { margin-top: 20px; padding: 18px; border: 1px solid #dce7e0; border-radius: 12px; }
summary { cursor: pointer; font-size: 14px; font-weight: 650; line-height: 1.8; overflow-wrap: anywhere; }
.case-form { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 1fr); gap: 12px; }
.full { grid-column: 1 / -1; }
.case-form button { justify-self: start; }
.case-list { padding-left: 20px; margin: 16px 0 0; }
.case-list li { margin: 10px 0; overflow-wrap: anywhere; }
.case-list span, .case-list small { display: block; color: #677b72; font-size: 12px; margin-top: 4px; }
h3 { margin: 0 0 14px; font-size: 16px; }
.run-row label:first-child { flex: 1; }
.run-row label:nth-child(2) { width: 145px; }
.empty-state { padding: 14px; background: #f4f8f5; border-radius: 8px; font-size: 14px; }
.result-heading { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 10px; align-items: start; }
.result-heading > div { display: flex; flex-wrap: wrap; gap: 8px; }
.run-meta { display: flex; flex-wrap: wrap; gap: 8px 18px; font-size: 12px; color: #677b72; }
.version-line { font-size: 12px; line-height: 1.8; overflow-wrap: anywhere; }
code { font-size: 11px; }
.metric-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin: 18px 0; }
.metric-grid article { display: grid; gap: 7px; padding: 14px; border: 1px solid #dce7e0; background: #f7faf8; border-radius: 10px; }
.metric-grid small { font-size: 12px; color: #677b72; }
.metric-grid strong { font-size: 25px; font-variant-numeric: tabular-nums; }
.metric-grid span { font-size: 11px; color: #677b72; line-height: 1.6; }
.case-result { border-top: 1px solid #dce7e0; padding: 12px 0; }
.case-result p { font-size: 13px; line-height: 1.8; overflow-wrap: anywhere; }
.path { color: #356b54; }
.hit-table { overflow-x: auto; }
table { width: 100%; border-collapse: collapse; text-align: left; font-size: 12px; }
th, td { border-bottom: 1px solid #e4ebe7; padding: 10px 8px; vertical-align: top; }
td:nth-child(2) { overflow-wrap: anywhere; min-width: 150px; }
td small { display: block; margin-top: 4px; color: #677b72; }
.export-hint { margin-bottom: 0; }
.history-section { margin-top: 20px; }
.history-list { list-style: none; padding: 0; display: grid; gap: 8px; }
.history-list button { width: 100%; display: flex; justify-content: space-between; gap: 12px; align-items: center; text-align: left; padding: 12px; border: 1px solid #dce7e0; border-radius: 9px; background: white; color: inherit; cursor: pointer; font: inherit; font-size: 13px; }
.history-list button[aria-pressed="true"] { border-color: #468164; background: #f1f7f3; }
.history-list button:disabled { cursor: wait; opacity: .7; }
.history-list small { display: block; color: #677b72; margin-top: 6px; overflow-wrap: anywhere; }
.history-list b { flex-shrink: 0; font-size: 12px; }
.history-pagination { display: flex; align-items: center; justify-content: flex-end; gap: 12px; font-size: 13px; }
@media (max-width: 640px) {
  .evaluation-content { padding: 16px 12px; }
  .modal-header { padding: 18px 16px; }
  .modal-header h2 { font-size: 18px; }
  .metric-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .case-editor, .run-section, .results { padding: 12px; }
  .case-form { grid-template-columns: minmax(0, 1fr); }
  .run-row label:first-child { flex-basis: 100%; }
}
</style>
