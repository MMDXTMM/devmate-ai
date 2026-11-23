# DevMate AI 核心代码与毕业答辩手册

依据：2026-11-23 当前实现。按“先说业务，再说代码，再说失败怎样处理”的顺序学习。不要逐字背本手册，练到能自己修改一个小行为并跑测试。

## 1. 先会讲这段话

> 我的系统面向刚接触一个代码仓库的学习者。它先把源码、文档和配置建立索引，再结合代码证据整理项目用途、模块和业务流程。用户可以先看通俗导览，需要深入时再点源码或继续提问。模型负责解释和规划取证，Java 后端负责权限、版本、预算、真实证据和结果校验。我还提供固定题集的检索评测，用来检查系统能否定位到人工标注的代码位置。

老师追问个人工作时，指向实际的源码组织、证据校验、工具执行边界、状态机、界面和评测，不把调用基础模型说成自己训练模型。

## 2. 需要先认识的八个词

| 名称 | 通俗理解 | 在本项目中的对象 |
| --- | --- | --- |
| revision | 给源码某一版拍的照片 | Git commit 标识；防止旧解释引用新源码 |
| document | 一本书里的一个文件 | `knowledge_document` 的文件路径和版本 |
| chunk | 可以单独检索的一小段内容 | Java 类/方法等结构，或其他语言的文本片段 |
| AST | 按语言语法拆出来的结构树 | 本项目通过 JDK 编译器解析 Java，不是按正则猜所有 Java 方法 |
| Embedding | 把文本变成可比较的数字特征 | 可选的向量提供方；LOCAL 为哈希特征，不是真正语义模型 |
| RAG | 回答前先找相关资料 | 检索真实代码，再把证据加入模型上下文 |
| Tool Calling | 模型提出一个受限操作请求 | 后端只执行允许的搜索/读取/关系查询 |
| SSE | 服务端不断往前端推送事件 | 逐段显示回答、证据、状态，直到完成或失败 |

## 3. 整体业务链

```mermaid
flowchart LR
    A[导入仓库] --> B[扫描与分层解析]
    B --> C[MySQL 文件与片段索引]
    C --> D[抽样证据与结构化导览]
    C --> E[问题检索与预算裁剪]
    D --> F[先看用途和业务流程]
    F --> E
    E --> G[受控补充取证]
    G --> H[流式解释与源码引用]
    C --> I[固定题集检索评测]
```

系统本身是 Java Spring Boot + Vue + MySQL 的模块化单体。它分析的目标仓库可以使用其他语言，系统实现语言与被分析语言是两回事。

## 4. 第一课：一个仓库怎样变成能检索的代码

建议先读 [SourceImportController](../src/main/java/com/devmate/knowledge/controller/SourceImportController.java)，再读 [SourceImportService](../src/main/java/com/devmate/knowledge/service/SourceImportService.java) 的 `importSource`，最后读 [SourceImportStateService](../src/main/java/com/devmate/knowledge/service/SourceImportStateService.java) 的 `prepare/complete/fail`。

入口是 `POST /api/projects/{projectId}/imports`。Controller 做路径参数校验并调用 Service，不查询 Mapper。

执行链是：

1. `prepare` 检查权限、项目和导入状态，用条件更新阻止并行导入，保存运行任务。
2. `WorkspaceManager` 建立受限工作目录，`GitSourceClient` 获取仓库及准确 revision。
3. `ProjectSourceScanner` 按文件类型、路径和大小等约束扫描，拒绝不安全路径。
4. 相同 revision 且结构版本未变可以直接完成；结构版本变化要显式重建，不能默默用新算法覆盖旧索引。
5. `planIncremental` 对内容哈希等信息做复用计划。需要重解析的文件分别进入 Java、配置、SQL 或文本解析器。
6. `complete` 在短事务内保存文件、Chunk 和关系，并将任务/项目设为成功；异常走失败状态及可读错误。

**为什么拆两个 Service？** `SourceImportService` 编排 Git/文件等慢操作；状态 Service 单独承载 Spring 事务代理。网络和模型操作若放在长事务里，会长时间占数据库连接和锁。单独的 Bean 也避免同类自调用使事务注解失效。

项目常见状态是 `CREATED → INDEXING → READY/FAILED`；导入任务有自己的状态。失败不等于数据库里可以随便手动改回 READY。

### Java 与其他语言的差别

[JavaSourceParser](../src/main/java/com/devmate/knowledge/source/JavaSourceParser.java) 的 `parseContent` 获取 `ToolProvider.getSystemJavaCompiler()`，用 `JavacTask.parse()` 和 `TreePathScanner` 提取类、方法、位置及引用。`-proc:none` 禁用注解处理。它做语法解析，不代表编译成功，更不代表运行时调用链完全可知。

[TextSourceParser](../src/main/java/com/devmate/knowledge/source/TextSourceParser.java) 按最多约 60 行、6000 字符切片，保留行号、内容哈希并处理部分常见凭证字面量。这条通路不产生完整语言 AST 或确定的调用关系。

**练习：** 找一个 Python 文件和一个 Java 方法，在“项目结构”分别打开，说明为什么一个标为文本片段，另一个可以有方法符号。

## 5. 第二课：怎样把代码整理成初学者能读的导览

读 [ProjectUnderstandingReportService](../src/main/java/com/devmate/knowledge/service/ProjectUnderstandingReportService.java) 的 `create/executeModel/validateGuide`，配合 [ProjectGuideEvidenceService](../src/main/java/com/devmate/knowledge/service/ProjectGuideEvidenceService.java) 的 `sample`。

报告入口是 `/api/projects/{projectId}/understanding-reports`。它先确认请求 revision 与当前业务地图一致，再收集有限证据并选择当前账户模型。

取样逻辑先读主要 README，再按实现角色、相关性和子项目分配有限预算；目录清单表示“已索引”，不等于每个文件都读过。README 的功能介绍也不自动成为“已经实现”的证明。

模型收到版本化 Prompt 和本轮证据，返回结构化内容，包含项目用途、模块、流程、术语、未知问题等。[SpringAiProjectUnderstandingModel](../src/main/java/com/devmate/agent/model/SpringAiProjectUnderstandingModel.java) 通过 Spring AI 把输出转换为契约对象，并读取真实模型用量。

### 核心不是只写一句“不要胡说”

[ProjectGuideValidator](../src/main/java/com/devmate/knowledge/service/ProjectGuideValidator.java) 会检查：

- 内容、数组数量、文字长度、模块 ID 等基本结构。
- 结论引用的证据必须来自本轮样本，模块关联必须存在。
- 观察或推断结论需要证据；UNKNOWN 不能同时标成已实现。
- 流程分支只能引用存在的步骤，并且必须有依据。
- 计划中或未核实的能力不能包装成已实现亮点。

[ProjectGuideEvidenceReferences](../src/main/java/com/devmate/knowledge/service/ProjectGuideEvidenceReferences.java) 把长 Chunk ID 暂时映射成 E1、E2 等短引用，再由宿主恢复并拒绝陌生引用。这样减少模型抄错长 ID 的机会，存储/API 仍保留真实字符串 ID。

报告保存引用和宿主版本信息，读取时按真实 Chunk 回填证据。校验可以检查来源、结构和引用合法性，**不能证明自然语言结论必然被引用内容支持**；仍需人工抽查语义。

**练习：** 在 `ProjectGuideValidatorTest` 找到一个非法引用或未知状态的测试，解释为什么必须拒绝保存为成功导览。

## 6. 第三课：问题怎样找到相关代码

读 [ContextRetrievalService](../src/main/java/com/devmate/knowledge/retrieval/ContextRetrievalService.java) 的 `search/loadRelevantCandidates/applyBudget`，以及 [LexicalGraphRanker](../src/main/java/com/devmate/knowledge/retrieval/LexicalGraphRanker.java)、[HybridRetrievalRanker](../src/main/java/com/devmate/knowledge/retrieval/HybridRetrievalRanker.java)。

输入：项目 ID、问题、revision、可选种子 Chunk、K 和 Token 预算。输出：实际排名、代码位置、有限预览、选取原因及裁剪/覆盖信息。

1. 校验访问权限和版本，所有查询限定项目及 revision。
2. 在授权版本中先按显式符号、路径、文本召回，再施加候选上限。SQL 的 `LOCATE({0}, ...)` 使用参数绑定，不把用户输入拼成 SQL。
3. 如果存在种子，验证其归属，再扩展已索引的一跳引用关系。日常检索还可参考已保存导览主题；固定评测关闭这一辅助。
4. 关键词排序考虑符号、路径、内容词、候选内 IDF、显式目标与种子/关系权重。这不是训练出来的神经检索器。
5. 向量模式在同项目/revision/provider/model/dimensions 范围检索。HYBRID 用 RRF 合并排名，基本思想是累加 `1/(60+名次)`，避免直接相加不同量纲的原始分数。
6. 按内容哈希去重，再按 K 和 Token 预算选择；记录 TOP_K、TOKEN_BUDGET、DUPLICATE_CONTENT 等原因。

当前 Token 为字符近似估算，用于限制上下文，不是模型计费 Token。长方法按实际预览计算预算，预览截断不代表后半段不存在。

[MySqlVectorStore](../src/main/java/com/devmate/knowledge/vector/MySqlVectorStore.java) 使用 MySQL 中保存的向量，以 256 条游标分页扫描、计算余弦相似度，用 Top-K 堆保留较好候选，并有总扫描上限。它没有使用 MySQL 原生 ANN 索引或专门向量数据库；规模大时线性扫描是明显限制。

**练习：** 同一问题把预算从 4000 调到 500，观察采用片段和裁剪原因；解释为什么“片段更少”不一定是模型故障。

## 7. 第四课：为什么叫受控问答，而不是任意 Agent

读 [ProjectConversationService](../src/main/java/com/devmate/conversation/service/ProjectConversationService.java) 的 `stream/runStream`，再读 [ConversationEvidenceResearch](../src/main/java/com/devmate/conversation/service/ConversationEvidenceResearch.java) 的 `begin/explore/execute`。

发送消息入口：`POST /api/projects/{projectId}/agent-conversations/{conversationId}/messages/stream`。

处理步骤：成员及会话归属校验 → 检查幂等键和问题摘要 → 核对会话 revision → 初次检索 → 保存运行消息和证据指针 → 后台取证 → 流式回答 → 完成/失败/取消持久化。

追问中出现“它、刚才、继续”等表达时，可以借用上一主题；显式函数名、路径优先定位。历史有消息与字符预算，主题备忘也不是无限长期记忆。

模型的取证请求只允许三个工具：

| 工具 | Java 真正执行的事情 | 边界 |
| --- | --- | --- |
| `search_code` | 在固定项目和 revision 中搜索代码 | 有问题长度、K 和上下文预算 |
| `read_code` | 读取真实 Chunk 的指定行区间 | 再次校验归属、版本、行号与字符上限 |
| `related_code` | 查询已有直接关联的代码 | 一跳关系，不推断动态调用 |

工具名、参数字段和 Chunk 归属由 Java 校验；重复调用跳过。默认最多 3 次取证、35 秒、24000 证据字符，实际参数见 [ProjectConversationProperties](../src/main/java/com/devmate/agent/config/ProjectConversationProperties.java)。超时保留已得到证据并加覆盖提示，不能把没读到的内容当成事实。

`runStream` 先推消息和证据状态，取证后重新组装最终上下文，再流式输出 token，最后写入完成状态。用户取消时走 CANCELLED，晚到输出不能伪装成功；前端连接关闭与显式服务端取消不是同一个概念。

这套工具不提供任意 Shell、SQL 或数据库访问。模型只是选择受控读取请求，执行权在宿主后端。

**练习：** 用自己的话解释“模型想读一个文件”和“模型能执行任意命令”之间，后端多做了哪些校验。

## 8. 第五课：怎样证明检索没有只凭感觉变好

读 [RetrievalEvaluationService](../src/main/java/com/devmate/knowledge/service/RetrievalEvaluationService.java) 的 `run/snapshot/datasetFingerprint`，页面是 [RetrievalEvaluationModal](../frontend/src/components/RetrievalEvaluationModal.vue)。

人工题目先指定预期文件和可选符号；运行时在指定 revision 找到预期 Chunk 集合，再执行检索，比较实际 Chunk ID。预期答案不会传给检索服务用于“帮忙答对”。

本轮优化保存了预期快照、实际排名、行号、预算、耗时、模式与覆盖标记，MySQL 原来的 JSON 字段可容纳这些可选扩展。旧运行没有审计快照，就显示缺失，不用新答案倒填。

同一题集按题名排序，将题目/问题/K/预期定义序列化后计算 SHA-256。指纹用于识别标注变化，不包含运行模式和预算，后两者另行比较。它不能替代完整实验环境，也不是防篡改签名。

四个分数的例子见 [操作说明](RETRIEVAL_EVALUATION_GUIDE.md)。预期未解析不进入均值；所有题都未解析则拒绝生成误导分数。向量模式降级时也拒绝冒充成功对照。

**练习：** 新建两个正常题和一个故意写错路径的题，解释为什么总数为 3、有效题为 2，以及这三个题为什么不能证明系统对所有项目都准确。

## 9. 第六课：权限、存储与前端如何协作

主要表的职责：

| 表 | 保存什么 |
| --- | --- |
| `project`、`project_member` | 项目与账户访问关系 |
| `index_task` | 导入状态、版本及统计 |
| `knowledge_document`、`knowledge_chunk`、`code_reference` | 文件、内容片段、静态引用 |
| `embedding_vector` | 对应模型和维度的向量 |
| `project_understanding_report` | 版本化导览、证据引用、模型和任务信息 |
| `conversation`、`conversation_message` | 会话、消息、状态和证据指针 |
| `retrieval_evaluation_case`、`retrieval_evaluation_run` | 人工标注及每次检索评测快照 |

[ProjectAccessService](../src/main/java/com/devmate/user/service/ProjectAccessService.java) 查询用户与项目成员关系；业务 Service 还检查会话、Chunk 或任务是否属于路径中的项目。前端藏按钮不能替代后端鉴权。项目隔离防跨仓库串数据，revision 隔离防版本混用。

[ProjectUnderstandingWorkspace](../frontend/src/components/ProjectUnderstandingWorkspace.vue) 把导览、源码和提问作为主入口，将审查与评测放到折叠的高级区；[apiClient](../frontend/src/services/apiClient.ts) 统一附加会话认证、解析错误和请求 ID。新评测组件用异步代次检查，关闭或换项目后忽略旧请求，避免把 A 项目的结果显示到 B。

数据库 BIGINT 在 Java 中是 Long，发送给 TypeScript 时转成字符串。JavaScript Number 超出安全整数范围会丢精度，错误的 Chunk ID 会直接影响证据归属和读取。

## 10. 高频答辩问题

| 老师可能问 | 你应讲清的要点 |
| --- | --- |
| 和把 README 丢给 ChatGPT 有什么区别？ | 本系统有索引、版本/权限、实现证据、结构校验、可点源码与任务/评测记录；仍需要模型解释，不能保证每个结论正确 |
| 是否支持所有项目？ | 支持扫描器允许的文本项目；Java 有更深 AST，其余主要文本切片。不能泛称任意语言、二进制和动态行为都能完整解析 |
| 为什么不用微服务？ | 当前规模和部署需求适合模块化单体，边界清楚而运维简单；没有独立扩缩容或发布依据时不拆分 |
| 为什么使用 MySQL 存向量？ | 沿用已有基础设施便于本科项目复现；用分页和堆控制内存，但查询仍近似线性，不能宣传海量高并发能力 |
| 为什么关键词还要保留？ | 函数名、路径和精确标识很适合确定性检索；语义模型可处理改写，但也会漏掉精确目标 |
| HYBRID 是否一定更好？ | 不一定，需同题同版本同预算实测；LOCAL 哈希结果不能充当语义模型证据 |
| 怎么防模型幻觉？ | 限制来源、结构、引用和执行工具，显示未知与覆盖；这些降低风险，不能保证语义完全正确 |
| 证据引用存在是否就证明解释正确？ | 只能证明引用合法且属于样本；“结论被内容支持”需要进一步人工或独立评价 |
| README 说支持的功能能直接写进结论吗？ | 只能说明文档宣称；实现状态需要代码证据，没覆盖要明确未核实 |
| 为什么同 revision 还需要结构版本？ | commit 不变，解析算法可能变；结构版本区分产生索引的方法，必要时显式重建 |
| 多轮记忆是什么？ | 有预算的成功历史、主题和备忘，不是无限记住每次对话；新源码版本要新建会话 |
| 工具出错或超时怎么办？ | 宿主记录可读状态/限制，保留已取证内容或失败，禁止自动提高权限和无限循环 |
| 没模型服务还能演示吗？ | 已保存导览、历史、源码和 LEXICAL 评测可读取；新生成导览与回答仍需要可用账户模型，不能拿缓存冒充新生成 |
| 为什么分数很高，答案仍可能错？ | 检索分数只评价定位；模型可能误读正确代码，还要评价答案忠实度与完整性 |
| 为什么某个题没算进总分？ | 预期在当前索引里不存在，属于标注/覆盖问题；单独报告有效数，不能静默删除困难题 |
| 为什么事务不包住整个导入？ | Git、文件、模型耗时不可控；短事务保存状态，外部操作在事务外，失败显式落库 |
| 新增评测字段需要迁移数据库吗？ | 本次只扩展原有 JSON 数组的可选字段；旧记录缺失时兼容读取，若以后新表/列变化仍新增 Flyway 迁移 |
| 如何证明你理解自己项目？ | 现场沿一次请求找到 Controller、Service、状态与数据，再修改一个行为、解释对应测试和失败路径 |
| 本科项目的创新在哪里？ | 如实讲面向初学者的产品组织和证据约束工程实现，不称自己首创 AST/RAG/Agent；有效性靠真实实验论证 |
| 后续最值得做什么？ | 固定多语言真实题集、真实语义模型对照、人工答案审核及初学者理解任务，之后再考虑有证据支持的性能优化 |

## 11. 8～10 分钟演示顺序

1. 约 1 分钟介绍用户、问题和系统范围。
2. 约 2 分钟打开保存的公开项目导览，讲用途、模块和一条流程，再点代码核对；说明静态阅读与未覆盖内容。
3. 约 2 分钟提出一个明确实现问题，展示证据和流式回答。提前测试模型连接，并准备已保存历史作为网络故障时可解释的备用演示。
4. 约 1 分钟展示固定题集、实际排名、有效题数及导出，解释一个失败/未解析案例。
5. 约 2 分钟沿导入或问答请求讲核心代码和事务/安全边界。
6. 余下时间说明真实验证、局限和个人工作，按老师要求回答。

不要在正式答辩现场临时克隆大型陌生仓库、重建付费向量或等待长时间模型生成。预先准备的结果要如实说明生成时间与模型，演示读取不能说成刚生成。

## 12. 自测清单

- 不看文档，画出导入到问答的数据流；区分“存储源码的索引”和“只存引用的报告/消息”。
- 找到一个权限失败测试、一个模型引用失败测试、一个检索预算测试，说清输入和预期。
- 手算一题 Recall/Precision/RR，再用导出 JSON 核对。
- 修改新评测界面的一个说明或预算校验，知道应运行哪些前后端测试。
- 用两分钟说明系统尚不能证明的三件事：全语言 AST、完全消除幻觉、初学者效率必然提升。

学到可以自己定位并修复一个问题，比背出所有类名更适合应对答辩追问。
