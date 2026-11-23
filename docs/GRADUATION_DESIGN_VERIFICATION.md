# 毕业设计补强验收记录

日期：2026-11-23。本记录对应检索评测快照、初学者操作入口、导出及答辩材料这一轮；不代表已经完成所有毕业论文实验。

## 自动化验证

| 检查 | 本轮结果 |
| --- | --- |
| `./mvnw test` | 339 项，337 通过，0 失败、0 错误；2 项 `DockerGenerationSandboxTest` 因未设置 `DEVMATE_SANDBOX_IT` 默认跳过 |
| `npm test -- --run` | 36 个文件、204 项通过，包含最终连续加题体验修正 |
| `npm run build` | TypeScript 检查与 Vite 生产构建通过 |
| `node --test benchmarks/review-fixtures/verify-live-imports.test.mjs benchmarks/review-fixtures/run-review-ab.test.mjs` | 48 项通过；这是工具单元/夹具测试，没有重新执行远程真实模型 A/B |
| 差异与资料检查 | `git diff --check`、新增文档本地相对链接检查；改动清单未包含本地配置、密钥、构建产物或导入源码 |

新增回归覆盖：预算边界、逐题真实排名、字符串 ID、快照不受后续预期修改影响、旧 JSON 回读、未解析题处理、相同题集指纹、实际模式、主题提示隔离、四个评测入口的跨账户拒绝、未登录拒绝、OpenAPI、前端空态/失败/防重/旧响应、导出白名单和 Markdown 转义。

已有认证、模型连接、源码导入、导览、聊天、代码审查与项目生成的自动化测试随全量一起执行；不能据此声称所有真实模型、容器和外部服务在本轮均已联调。

## 真实 MySQL 与浏览器验证

- 使用仓库原有 `scripts/start-local.sh` 复用本地密钥并连接本机 MySQL；Flyway 校验现有 31 个迁移通过，本次无新迁移。`GET /api/health` 返回 UP。
- 前端 `http://127.0.0.1:5174/`，后端 `http://localhost:8080/`。复用原前端服务，刷新载入新代码。
- 使用本地测试账户已有的公开 **Python 示例 · itsdangerous**，通过页面读取保存导览和 `src/itsdangerous/encoding.py` 实现，核实 `base64_encode/base64_decode` 的实际位置。没有运行目标 Python 仓库。
- 在独立题集 `thesis-smoke-20261123` 保存两个编码定位题，以及一个故意指向不存在文件的异常题。没有修改模型连接或已有导览。
- 页面运行 LEXICAL、每题 K=3、预算 800；重新关闭/打开弹窗后，从 MySQL 读取到同一记录、指纹及逐题证据。
- JSON、Markdown 两种下载均完成，随后解析下载内容核对有效数、预算、实际首位文件、字符串 Chunk ID、NOT_RUN，以及不含 excerpt/apiKey 字段。
- 未登录直接发送评测请求，返回 HTTP 401 / 40100。跨用户 403 另由自动化集成测试覆盖。
- 检查实际窄视窗排版、可折叠详情及连续添加用例；修正第一题保存后自动收起编辑区的问题。

该样例保留在本地，方便再次演示；未自动删除测试题集。基线页面只能取题集最新一次结果；此限制已由下文阶段2的历史回看消除。

### 本次运行快照

| 项目 | 值 |
| --- | --- |
| 源码 revision | `672971d66a2ef9f85151e53283113f33d642dabd` |
| 运行 ID | `2124698959530774529` |
| 题集 SHA-256 | `cf0feec6e9eb61c23b8d23fe7c9c8f328dad4d5c927c10b946b19c1e81c65cf0` |
| 总题 / 预期可解析 | 3 / 2 |
| Recall@K / Precision@K | 1.000000 / 0.333333 |
| HitRate@K / MRR | 1.000000 / 1.000000 |
| 模式与配置 | LEXICAL / lexical-graph-v3 |

两个有效题均定位到预期文件，缺失路径题被明确排除，不混入均值。首题其余排名中也出现非目标代码/配置，Precision 只有 1/3；这说明不能只报首位命中就宣称上下文全部相关。这是三题冒烟验证，不是正式效果实验，也不是“多语言准确率 100%”。

### 本机验收产物

- JSON：`~/Downloads/retrieval-evaluation-2124698959530774529.json`
- Markdown：`~/Downloads/retrieval-evaluation-2124698959530774529.md`
- 操作步骤截图：`/tmp/devmate-thesis-evaluation-steps.jpg`
- 评测结果截图：`/tmp/devmate-thesis-evaluation-result.jpg`
- 测试日志：`/tmp/devmate-thesis-backend-full.log`、`/tmp/devmate-thesis-frontend-full.log`、`/tmp/devmate-thesis-build.log`、`/tmp/devmate-thesis-benchmarks.log`。

产物保存在仓库外，日志和临时截图可能被本机清理。需要归档时保存经过核对的公开样例和脱敏结果，不提交本地密钥或导入工作区。

## 尚未验证的论文结论

没有重新调用付费聊天模型，没有运行真实语义 Embedding 对照，也没有招募初学者或计算理解效率提升。基线阶段尚未编写论文，阶段4已补充公开高校模板规则下的Word初稿；本校最终格式和答辩PPT仍待补齐。相应实验协议和论文组织已经写在 [调研与路线](GRADUATION_DESIGN_RESEARCH.md)，核心代码阅读、演示及问答见 [答辩手册](CORE_CODE_DEFENSE_GUIDE.md)。


## 阶段2与阶段3补充验收

- 阶段2应用检查点eb68a9f：后端340项，338通过，0失败/错误，2项Docker环境用例默认跳过；前端36文件206项通过，生产构建成功。日志`/tmp/devmate-stage2-{backend,frontend,build}.log`。
- 实际重启本机MySQL后端8080与前端5174。独立验收项目2124882024677281793导入公开ItsDangerous固定commit；原模型配置和已有项目未更改。历史接口实际保存2条不同预算运行，第一页匹配最新ID，旧详情保持800预算，浏览器点选与窄屏排版检查通过。
- 阶段3实验检查点0e0d506：公开题集12定位题+1缺失控制、预算800/4000各3次，完整原始audit在`benchmarks/retrieval/results/itsdangerous-20261123.json`。2项复算工具测试通过，六次保存指标均可复算。
- 两预算的HitRate/MRR均0.75；Recall分别0.482738/0.503571。P07/P08/P09三个纯中文题失败保留。单仓库、实现方标注、文件级相关，不是全语言准确率或用户研究。未调用语义Embedding/聊天模型。
- 原“仅最新一次”限制已由阶段2历史回看消除；失败评测请求仍不新增运行行。无数据库迁移，Flyway仍31。

## 阶段4论文初稿验收

- `thesis/thesis.md`包含中英文摘要、七章、5图、5表、7条已核对来源的参考文献及两个附录；约10048个中文字符。可编辑Word为`thesis/DevMate_AI_毕业论文初稿.docx`，构建源和正式模板样式来源同时保存。
- 按浙江财经大学公开软件工程LaTeX模板中已核实的A4、页边距、字体字号和行距重建Word；不是原DOCX保真转换，也不是本校最终格式认证。外校身份和示例正文未复制，个人信息、签署材料及致谢由学生本人据实补充。
- 最终渲染28页，正文从物理第6页开始编号1；38个目录项与最终PDF页码一致。逐页图像检查完成，最终字段修正后仅第15页发生变化，已重新查看；图表、续表表头和页脚可读。
- 论文中的6次实验结果与已归档audit一致；真实语义模型、真人任务研究及未读文献全文均未写成已完成。脚本语法检查、目录/图表结构核对、指标复算及差异检查通过。
- 本阶段没有业务代码或数据库变更，沿用阶段2后端340项（338通过、2跳过）、前端206通过和生产构建结果。后续重点见[交付计划](THESIS_DELIVERY_PLAN.md)第6节。
