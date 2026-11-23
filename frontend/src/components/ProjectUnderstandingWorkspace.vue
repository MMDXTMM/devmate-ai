<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import WorkspaceProjectGuide from './WorkspaceProjectGuide.vue'
import { ApiError, projectApi } from '../services/projectApi'
import type { Project, ProjectUnderstandingReport, ReviewWorkflow, SourceDocument, SourceReference } from '../types/project'

const props = defineProps<{
  project: Project
  parsing: boolean
  rebuilding: boolean
  deleting: boolean
  reviewing: boolean
  reviewWorkflow?: ReviewWorkflow
}>()

const emit = defineEmits<{
  reportLoaded: [report: ProjectUnderstandingReport | null]
  back: []
  structure: []
  configureModel: []
  chat: [question?: string]
  search: [query: string]
  reparse: []
  rebuild: []
  diff: []
  staticAnalysis: []
  review: []
  runReview: []
  refreshReview: []
  evaluation: []
  retrievalEvaluation: []
  edit: []
  delete: []
}>()

const documents = ref<SourceDocument[]>([])
const references = ref<SourceReference[]>([])
const loading = ref(false)
const errorMessage = ref('')
let overviewEpoch = 0
onBeforeUnmount(() => { overviewEpoch += 1 })

const supportsJavaReview = computed(() => loading.value || !documents.value.length || documents.value.length >= 200 || documents.value.some(item => item.fileType === 'JAVA'))
const sourceFiles = computed(() => documents.value.filter((item) => item.sourceKind === 'SOURCE_CODE'))
const configurationFiles = computed(() => documents.value.filter((item) => item.sourceKind === 'CONFIGURATION'))
const databaseFiles = computed(() => documents.value.filter((item) => item.sourceKind === 'DATABASE_SCHEMA'))
const totalSymbols = computed(() => documents.value.reduce((total, item) => total + item.chunkCount, 0))
const resolvedReferences = computed(() => references.value.filter((item) => item.resolved).length)
const packages = computed(() => {
  const values = sourceFiles.value
    .map((item) => item.packageName)
    .filter((item): item is string => Boolean(item))
  return new Set(values).size
})
const recentDocuments = computed(() => documents.value.slice(0, 6))
const reviewStages = computed(() => [
  { key: 'SOURCE_IMPORT', label: '源码解析', completed: Boolean(props.reviewWorkflow?.indexTaskId) },
  { key: 'DIFF', label: '变更定位', completed: Boolean(props.reviewWorkflow?.reviewTaskId) },
  { key: 'STATIC_ANALYSIS', label: '静态检查', completed: Boolean(props.reviewWorkflow?.staticAnalysisTaskId) },
  { key: 'EMBEDDING', label: 'RAG 索引', completed: Boolean(props.reviewWorkflow?.embeddingTaskId) },
  { key: 'AGENT_REVIEW', label: 'Agent 审查', completed: Boolean(props.reviewWorkflow?.aiReviewTaskId) },
])

const persistedReviewRunning = computed(() => props.reviewWorkflow?.status === 'RUNNING')
const reviewActionDisabled = computed(() => props.reviewing || props.parsing || props.rebuilding || persistedReviewRunning.value)
const reviewActionLabel = computed(() => {
  if (props.reviewing || persistedReviewRunning.value) return '审查进行中'
  if (props.reviewWorkflow?.status === 'SUCCEEDED') return '重新审查'
  if (props.reviewWorkflow?.status === 'FAILED') return '重新审查'
  return '开始代码审查'
})
const reviewActionDescription = computed(() => {
  if (props.reviewing || persistedReviewRunning.value) return '任务正在后台执行，请稍候或刷新状态'
  if (props.reviewWorkflow?.status === 'SUCCEEDED') return '重新执行变更定位、静态检查、RAG 取证和 Agent 审查'
  if (props.reviewWorkflow?.status === 'FAILED') return '根据失败阶段的恢复建议修复配置后重新执行'
  return '自动完成变更定位、静态检查、RAG 取证和 Agent 审查'
})

function reviewStageState(stage: { key: string; completed: boolean }) {
  if (stage.completed) return 'completed'
  if (props.reviewWorkflow?.status === 'FAILED'
      && props.reviewWorkflow.currentStage === stage.key) return 'failed'
  if ((props.reviewing || props.reviewWorkflow?.status === 'RUNNING')
      && props.reviewWorkflow?.currentStage === stage.key) return 'running'
  return 'pending'
}

function sourceKindLabel(kind: SourceDocument['sourceKind']) {
  return {
    SOURCE_CODE: '源码',
    DOCUMENTATION: '项目文档',
    CONFIGURATION: '配置',
    DATABASE_SCHEMA: '数据库结构',
  }[kind]
}

function formatDate(value?: string) {
  if (!value) return '尚未解析'
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(value))
}

async function loadOverview() {
  const epoch = ++overviewEpoch
  documents.value = []
  references.value = []
  loading.value = false
  errorMessage.value = ''
  if (props.project.status !== 'READY') return
  loading.value = true
  errorMessage.value = ''
  try {
    const [loadedDocuments, loadedReferences] = await Promise.all([
      projectApi.listSourceDocuments(props.project.id),
      projectApi.listSourceReferences(props.project.id),
    ])
    if (epoch !== overviewEpoch) return
    documents.value = loadedDocuments
    references.value = loadedReferences
  } catch (error) {
    if (epoch === overviewEpoch) errorMessage.value = error instanceof ApiError ? error.message : '项目概览加载失败'
  } finally {
    if (epoch === overviewEpoch) loading.value = false
  }
}

watch(
  () => [props.project.id, props.project.currentRevision, props.project.status] as const,
  () => void loadOverview(),
  { immediate: true },
)
</script>

<template>
  <section class="understanding-workspace" aria-labelledby="workspace-title">
    <header class="workspace-header">
      <div>
        <button class="back-button" type="button" @click="emit('back')">← 返回项目</button>
        <p class="eyebrow">PROJECT UNDERSTANDING</p>
        <h1 id="workspace-title">{{ project.name }}</h1>
        <p>{{ project.description || '已导入的项目' }}</p>
      </div>
      <div class="workspace-status">
        <span class="status ready"><i></i>已可理解</span>
        <small>最近解析 {{ formatDate(project.lastIndexedAt) }}</small>
      </div>
    </header>

    <WorkspaceProjectGuide :project="project" @report-loaded="emit('reportLoaded', $event)" @chat="emit('chat', $event)" @configure-model="emit('configureModel')" />

    <div v-if="errorMessage" class="notice error" role="alert">
      {{ errorMessage }}
      <button type="button" @click="loadOverview">重试</button>
    </div>

    <div v-if="loading" class="workspace-loading"><span class="loader"></span>正在整理项目结构…</div>
    <template v-else>
      <section class="workspace-start">
        <div class="workspace-section-heading">
          <div>
            <p class="eyebrow">START HERE</p>
            <h2>从这里理解项目</h2>
          </div>
          <p>先了解项目能做什么，再选择流程查看实现，最后追问或审查。</p>
        </div>

        <div class="workspace-primary-actions">
          <button type="button" @click="emit('structure')">
            <span class="action-index" aria-hidden="true">🧩</span>
            <b>查看项目源码</b>
            <small>{{ supportsJavaReview ? 'Java 静态入口与已解析链路；业务模块见上方导览' : '按文件和文本片段阅读实现，暂不生成语法调用链' }}</small><i>→</i>
          </button>
          <button type="button" @click="emit('chat')">
            <span class="action-index" aria-hidden="true">💬</span>
            <b>向项目提问</b>
            <small>让 AI 结合真实代码解释业务，并支持连续追问</small><i>→</i>
          </button>
        </div>

        <div v-if="reviewing || reviewWorkflow" class="review-workflow-status" :class="(reviewWorkflow?.status || 'RUNNING').toLowerCase()">
          <div class="review-workflow-heading">
            <div>
              <b v-if="reviewing || reviewWorkflow?.status === 'RUNNING'">审查任务正在运行</b>
              <b v-else-if="reviewWorkflow?.status === 'SUCCEEDED'">最近一次完整审查已完成</b>
              <b v-else>最近一次完整审查未完成</b>
              <small v-if="reviewing || reviewWorkflow?.status === 'RUNNING'">系统按固定顺序执行，当前阶段完成后会自动进入下一阶段。</small>
              <small v-else>系统按固定顺序执行，失败后不会继续消耗后续模型请求。</small>
            </div>
            <span>{{ reviewWorkflow?.status === 'SUCCEEDED' ? '完成' : reviewWorkflow?.status === 'FAILED' ? '失败' : '运行中' }}</span>
          </div>
          <div class="review-workflow-toolbar">
            <span v-if="reviewWorkflow?.status === 'RUNNING'">页面重新打开后仍可通过刷新恢复任务状态。</span>
            <span v-else-if="reviewWorkflow?.status === 'SUCCEEDED'">审查结果已保存，可直接查看最近报告。</span>
            <span v-else-if="reviewWorkflow?.status === 'FAILED'">请先按下方建议处理，再重新提交审查。</span>
            <span v-else>正在创建审查任务…</span>
            <div>
              <button v-if="reviewWorkflow?.status === 'SUCCEEDED'" type="button" @click="emit('review')">查看最近审查报告</button>
              <button type="button" :disabled="reviewing" @click="emit('refreshReview')">刷新状态</button>
            </div>
          </div>
          <ol>
            <li v-for="stage in reviewStages" :key="stage.key" :class="reviewStageState(stage)">
              <i></i><span>{{ stage.label }}</span>
            </li>
          </ol>
          <p v-if="reviewWorkflow?.status === 'FAILED'" role="alert">
            上次任务（{{ formatDate(reviewWorkflow.finishedAt || reviewWorkflow.createdAt) }}）失败原因：{{ reviewWorkflow.errorMessage }}。该记录不代表当前连接状态。<br />
            <strong>下一步：</strong>{{ reviewWorkflow.recoveryAction }}
          </p>
        </div>
      </section>

      <details class="advanced-analysis">
        <summary>
          <span><b>高级分析</b><small>代码审查、变更分析和评测按需使用</small></span>
          <i>⌄</i>
        </summary>
      <section class="understanding-summary" aria-label="解析结果">
        <div><strong>{{ sourceFiles.length }}</strong><span>源码文件</span></div>
        <div><strong>{{ totalSymbols }}</strong><span>结构项与文本片段</span></div>
        <div><strong>{{ packages }}</strong><span>源码包</span></div>
        <div><strong>{{ resolvedReferences }}</strong><span>已解析调用关系</span></div>
      </section>

        <div v-if="supportsJavaReview" class="advanced-review">          <button class="review-primary-action" type="button" :disabled="reviewActionDisabled" @click="emit('runReview')">
            <span class="action-index" aria-hidden="true">🛡️</span><b>{{ reviewActionLabel }}</b>
            <small>{{ reviewActionDescription }}；检查导入分支最新一次提交的变更，并消耗模型 API 额度</small><i>→</i>
          </button>
        </div>
      <section class="workspace-content-grid">
        <div class="workspace-files">
          <div class="workspace-section-heading compact-heading">
            <div><p class="eyebrow">PARSED CONTENT</p><h2>已识别内容</h2></div>
          </div>
          <dl class="content-breakdown">
            <div><dt>源码</dt><dd>{{ sourceFiles.length }} 个文件</dd></div>
            <div><dt>配置</dt><dd>{{ configurationFiles.length }} 个文件</dd></div>
            <div><dt>数据库</dt><dd>{{ databaseFiles.length }} 个迁移文件</dd></div>
            <div><dt>版本</dt><dd>{{ project.currentRevision?.slice(0, 10) || '—' }}</dd></div>
          </dl>
          <ul v-if="recentDocuments.length" class="workspace-file-list">
            <li v-for="document in recentDocuments" :key="document.id">
              <span>{{ sourceKindLabel(document.sourceKind) }}</span>
              <div><b>{{ document.fileName }}</b><small>{{ document.filePath }}</small></div>
              <em>{{ document.chunkCount }}</em>
            </li>
          </ul>
          <p v-else class="workspace-empty">还没有可展示的结构化文件，请重新解析项目。</p>
        </div>

        <div class="workspace-guide">
          <div class="workspace-section-heading compact-heading">
            <div><p class="eyebrow">LEARNING PATH</p><h2>推荐理解顺序</h2></div>
          </div>
          <ol>
            <li><span>1</span><div><b>了解项目用途</b><small>先看谁使用、输入什么、得到什么。</small></div></li>
            <li><span>2</span><div><b>选择一个能力</b><small>了解参与者、步骤与关键判断。</small></div></li>
            <li><span>3</span><div><b>查看实现依据</b><small>需要深入时再阅读源码、测试与配置。</small></div></li>
            <li><span>4</span><div><b>再开始修改</b><small>检索相关测试和影响范围，形成最小开发方案。</small></div></li>
          </ol>
          <div class="question-examples">
            <span>可以先问</span>
            <button type="button" @click="emit('chat', '请先用通俗中文介绍这个项目的用途和主要业务流程，先不展开技术细节，区分观察与未知。')">主要业务流程在哪里？</button>
            <button type="button" @click="emit('chat', '请解释这个项目接收什么输入、怎样处理、输出什么，区分观察与未知。')">输入输出是什么？</button>
            <button type="button" @click="emit('chat', '我第一次接触这个项目，修改一个功能前应该按什么顺序阅读代码和测试？请给出证据。')">修改功能从哪里开始？</button>
          </div>
        </div>
      </section>

        <div class="advanced-actions">
          <button type="button" @click="emit('search', '')"><b>搜索代码证据</b><small>直接使用 Hybrid RAG 检索</small></button>
          <button type="button" @click="emit('retrievalEvaluation')"><b>检索评测</b><small>用固定问题检验代码定位效果</small></button>
          <button type="button" @click="emit('diff')"><b>变更范围</b><small>查看最新 Git Diff 覆盖</small></button>
          <button v-if="supportsJavaReview" type="button" @click="emit('staticAnalysis')"><b>静态检查</b><small>检查确定性代码问题</small></button>
          <button v-if="supportsJavaReview" type="button" @click="emit('review')"><b>最近审查报告</b><small>读取已保存的结构化结果</small></button>
          <button v-if="supportsJavaReview" type="button" @click="emit('evaluation')"><b>审查评测</b><small>查看命中、误报和漏报</small></button>
        </div>
        <div class="workspace-management">
          <button type="button" :disabled="parsing" @click="emit('reparse')">{{ parsing ? '解析中…' : '重新解析源码' }}</button>
          <button type="button" :disabled="rebuilding" @click="emit('rebuild')">{{ rebuilding ? '重建中…' : '重建解析结构' }}</button>
          <button type="button" @click="emit('edit')">编辑项目信息</button>
          <button class="danger" type="button" :disabled="deleting" @click="emit('delete')">{{ deleting ? '删除中…' : '删除项目' }}</button>
        </div>
      </details>
    </template>
  </section>
</template>
