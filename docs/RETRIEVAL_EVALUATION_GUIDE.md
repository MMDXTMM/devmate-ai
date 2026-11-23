# 检索评测：操作、契约与解释边界

## 为什么做这项评测

系统先找代码，再用代码回答。这个入口检验第一步是否能找到人工标注的代码位置，不会生成聊天回答，也不自动重建向量索引。

## 页面操作

1. 成功导入项目后，打开“理解工作台 → 高级分析 → 检索评测”。Java、Python、TypeScript 等已索引项目都可使用。
2. 输入题集版本，例如 `login-v1`，点击“读取 / 新建题集”。没有历史记录是正常空态。
3. 填写用例名、问题、仓库内相对文件路径。可从“项目结构”复制真实路径；符号名可选，填写时必须与索引中的完整符号名一致。K 为 1～20。
4. 保存至少一个用例，先选择 LEXICAL，设置每题预算（100～12000，界面初始 4000），运行评测。
5. 查看有效题数/总题数、四个宏平均指标，展开每题核对预期文件与实际排名、符号及行号。
6. 导出 JSON 保存完整元数据快照，或导出 Markdown 整理论文材料。再次运行其他模式前先导出当前记录。

题集采用版本化管理；本次没有新增修改/删除题目功能。修正标注请新建版本，避免同名题集暗中变化。每题预期仅支持一个文件及可选符号；涉及多个文件的完整业务流程不能只靠一次定位分数评价。

## 指标例子

一题预期相关片段有 A、B，K=3；实际按顺序返回 X、A、Y：

- Recall@3 = 1/2：两个应找回片段只找回一个。
- Precision@3 = 1/3：三个名额有一个相关项，返回不足 K 条时分母仍为 K。
- 该题 Hit = 1：至少找对一次；整套题再平均成为 HitRate。
- 该题 RR = 1/2：第一个相关结果排第二；全套题的 RR 均值是 MRR。

均值只包含预期可解析的题。预期文件未索引会标记未解析，不把数据配置错误当成检索零分；全部未解析时请求失败，不保存一份误导性总分。

## 兼容的接口变化（2026-11-23）

路径未改变，所有接口继续要求登录和项目权限，ID 继续为字符串。

```http
POST /api/projects/{projectId}/retrieval/evaluation-cases
GET  /api/projects/{projectId}/retrieval/evaluation-cases?datasetVersion=login-v1
POST /api/projects/{projectId}/retrieval/evaluation-runs
GET  /api/projects/{projectId}/retrieval/evaluation-runs/latest?datasetVersion=login-v1
```

运行请求示例：

```json
{"datasetVersion":"login-v1","retrievalMode":"LEXICAL","tokenBudget":4000}
```

`retrievalMode` 省略仍默认 LEXICAL；`tokenBudget` 为新增可选整数，省略沿用服务器默认。数据库沿用 `retrieval_evaluation_run.result_json` 数组，未修改任何已执行迁移。

新增响应：

| 字段 | 含义 |
| --- | --- |
| `datasetFingerprint` | 根据保存的题目名称、问题、K、预期文件/符号生成 SHA-256；按名称排序，独立于运行模式、ID、预算和题集别名 |
| `cases[].audit.expectedFilePath/expectedSymbolName` | 运行时的人工预期快照，不从后续可变题目回填 |
| `audit.tokenBudget/usedTokens` | 实际检索预算与宿主估算的使用量；不是供应商计费 Token |
| `audit.configVersion/executedMode` | 每题实际检索配置与模式；未解析题为 NOT_RUN |
| `audit.embeddingProvider/embeddingModel` | 检索响应报告的 Embedding 配置；LEXICAL 不会因有此配置就发起 Embedding 调用 |
| `audit.candidateCount/vectorCandidateCount` | 候选规模，向量值为检索返回的向量候选数，不等于全库扫描数 |
| `audit.candidateLimitReached/referenceLimitReached/vectorLimitReached` | 是否触及覆盖上限 |
| `audit.elapsedMs` | 单题检索调用的墙钟耗时，不包含回答生成和预期解析 |
| `audit.hits[]` | 按排名保存 rank、字符串 chunkId、文件、符号、行区间、score、relevant；不复制源码 excerpt |

旧 JSON 没有 `audit` 时仍能读取，`audit` 和题集指纹为空，界面明确提示缺少历史证据。不能凭当前题目或当前算法反推旧运行的实际条件。

## 状态和失败路径

- 未登录 401；无项目权限 403；资源/历史不存在 404。
- 参数不合法、空题集、超题数限制、全部预期未解析、向量模式未就绪等返回可读 400；不写入成功结果。
- 同一版本用例名重复 409。创建用例有数据库事务；检索/Embedding 不包在长事务内。
- 一次成功运行创建一条 SUCCEEDED 记录。失败请求不新增运行行，界面保留上次已保存结果并显示错误；目前只保存成功运行，失败请求不新增历史行。
- 页面运行/保存期间阻止重复提交。关闭、切换项目或切换题集后，旧响应不能覆盖新界面。关闭弹窗不等同取消服务端运行，成功结果之后可重新读取。
- 向量模式需要已有对应 revision/provider/model/dimensions 索引；降级为关键词时，评测拒绝把降级结果记作 HYBRID/VECTOR 成功。

## 对照实验的固定条件

保持同一项目、revision、源码结构版本、题集指纹、每题 K 和预算，记录算法配置、Embedding 模型/维度、运行环境及上限。评测入口刻意跳过保存导览的主题种子，减少用户状态干扰；普通检索和聊天保留主题辅助。

题集 SHA-256 只能识别已保存的定义是否相同，**不是**完整环境指纹，也不是不可篡改签名。重新索引、算法或模型变化仍会影响结果，必须分别记录。关键词/混合两种模式的原始 score 不在同一量纲，主要比较排名指标。

LOCAL 的 `code-hash` 实现是哈希特征，不能代表真正语义 Embedding。四题合成回归全部命中只能证明这些测试没有退化，不能作为“所有项目准确率 100%”。

导出只选取评测字段和位置元数据，不附带模型 Key、额外服务器字段或源码片段。问题、符号和路径本身可能属于项目资料，公开论文请选公开样例或另行匿名化。

## 测试定位

- 后端：`RetrievalControllerTest`（指标、快照、不变预期、旧 JSON、预算、部分未解析、模式拒绝、固定题集指纹），`EvaluationTopicIsolationTest`（评测与交互主题隔离）。
- 认证：`AuthenticationAndProjectAccessTest`（跨用户四个评测入口、未登录），`OpenApiGovernanceContractTest`（预算范围、字符串 ID、元数据契约）。
- 前端：`RetrievalEvaluationModal.test.ts`（空态、保存、运行、防重、失败保留、旧响应忽略、历史兼容）、`retrievalEvaluationExport.test.ts`（白名单导出及 Markdown 转义）、工作台入口回归。

最终运行结果及真实 MySQL/浏览器检查见 [毕业设计验收记录](GRADUATION_DESIGN_VERIFICATION.md)。


## 评测历史契约（2026-11-23）

输入：有项目读取权限的用户、题集版本、页码和每页数量。`GET /api/projects/{projectId}/retrieval/evaluation-runs?datasetVersion=...&page=1&size=10` 返回统一PageResponse，size范围1–50，稳定按createdAt/id倒序；每行仅摘要，不加载完整result_json。`GET .../evaluation-runs/{runId}`返回该项目下指定运行的完整不可变快照，找不到或属于另一个项目返回404。两接口均先做项目授权，未登录401，跨用户项目403，非法参数400。

读取不改变题集、索引、模型或运行状态，不触发模型调用。前端按页选择记录后读取详情，运行或读取期间防重；切换项目/题集和关闭后忽略迟到响应。详情失败保留当前已保存结果。新评测成功后刷新第一页历史，即使刷新失败也保留本次成功结果。旧记录缺少audit时继续显示兼容提示；列表与详情不补造历史指纹。

验收覆盖：空页、分页与相同时间稳定排序、超范围参数、缺失/跨项目记录、账号权限、旧记录详情、历史选择/错误保留/关闭过期响应、全量回归。分页是实时列表，插入新记录后重新读取第一页；不是冻结的跨页数据库快照。
