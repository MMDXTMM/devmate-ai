# DevMate AI 软件工程毕业论文

`thesis.md`是正文事实源，`DevMate_AI_毕业论文初稿.docx`是可编辑Word。当前题目为《面向初学者的代码仓库理解与证据问答系统的设计与实现》。工程证据对应应用检查点eb68a9f；实验原始结果在0e0d506归档。

正文包含中英文摘要、七章、5张图、5张表、7条实际核对过来源的参考文献及复算/核心代码附录。它是一份实质初稿，学校、学号、导师等封面信息保留待填。本校模板、原创性声明、授权页、致谢和真实过程材料由学生按本校要求完善。外校模板只作为公开参考，不能冒称本校标准。

## 可重建来源

参考浙江财经大学官方2024年软件工程模板的A4、页边距、字号、正文行距与结构。MIT样式源及许可证在template-reference，原件哈希和Word适配差异在artifact.md。未复制原校徽、学校身份、示例正文或附带字体。

构建时使用Codex workspace dependency loader返回的Python和LibreOffice。当前实际解释器为 `/Users/dengxintong/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/bin/python3`；文档绘图额外依赖matplotlib 3.10.8，安装在临时目录，不更改项目的Java/Vue依赖。已验证的Python包版本保存在`requirements.txt`；临时目录被清理后应先恢复这些依赖。绘图使用macOS系统黑体路径，换平台需指定可用中文字体，并重新检查分页。

```sh
# 将下列解释器路径按自己的文档环境调整；项目启动不需要这些绘图依赖。
PYTHONPATH=/tmp/devmate-thesis-pylibs /Users/dengxintong/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/bin/python3 thesis/build_thesis.py --page-map thesis/toc-pages.json
# 首次渲染后，依据PDF生成页码映射，再以 --page-map thesis/toc-pages.json 重建。
```

`build_thesis.py`从Markdown生成Word，从公开实验JSON绘制指标图；需要Pillow、python-docx和matplotlib。五张PNG是论文图表素材；临时PDF和逐页PNG仅用于检查，不作为源代码或额外交付。目录页码以最后一次渲染为准，后续修改正文应重新构建并验证，不手工沿用旧页码。

当前Word最终渲染28页，约10048个中文字符，38项目录与实际页码一致，全部页面已逐页核对。

## 数据与论断

- 当前后端340项中338通过、2项默认跳过，前端206通过，构建成功；不能说容器及真实模型全部在本轮验证。
- 真实案例为一个公开Python库，12个定位题和1个无效控制题，预算800/4000各3次，LEXICAL、K3；没有付费模型调用。
- HitRate/MRR为0.75，保留3个纯中文失败题；这不是通用准确率或学习效率。更高预算只改善一题相关片段覆盖。
- 参考文献[1]仅阅读机构元数据与摘要，[2]/[3]仅阅读摘要，[4]仅阅读README；正文没有引用其未读全文的实验数值。
- 学生应核对所有预期位置和引用，自己阅读核心实现，并根据导师意见修订。代码和文稿中的AI辅助不能代替个人理解或真实材料。

## 答辩准备

沿`docs/CORE_CODE_DEFENSE_GUIDE.md`学习，先能讲清一次完整请求，再练习修改一个小行为并运行相应测试。演示保留成功与失败两个例子，解释为什么源码引用合法仍不代表语义完全正确。5–10分钟演示路线与复算命令见论文附录。
