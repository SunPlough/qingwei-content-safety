# 下一步改造建议

## 1. 把语义层替换成真正模型

当前的 `MockSemanticJudgeService` 只是占位实现。建议替换为：

- Spring AI + 大模型网关
- LangChain4j + 私有部署模型
- 独立文本分类服务（Java 调 HTTP）

## 2. 增加多路召回

第一层不要只有 `sensitive-word`，建议并联：

- 规则词典召回
- 正则召回（手机号、微信号、二维码引流话术）
- OCR / ASR 结果复扫
- 用户历史画像特征

## 3. Memory 落地

把 `InMemoryMemoryStore` 替换成：

- Redis：短期记忆
- MySQL：长期记忆与审计
- 向量库：案例检索 memory

## 4. Skills 更细

建议增加以下 skills：

- `BypassPatternMiningSkill`：挖掘规避写法
- `FalsePositiveCompressionSkill`：压缩误杀规则
- `ScenePolicyRoutingSkill`：按业务场景选阈值
- `DictionaryAutomergeSkill`：低风险自动入库，高风险待审批
