# 内容安全架构（隔离式规则核心版）

## 目标

第一层规则召回必须与后续层隔离，并完整保留 `houbb/sensitive-word` 的能力与性能。

## 架构拆分

### 1. Isolated Rule Core

组件：`SensitiveWordIsolatedRuleCore`

职责：

- 直接初始化 `SensitiveWordBs`
- 保留默认敏感词能力
- 保留 DFA 高性能匹配
- 开启 URL / 邮箱 / 数字 / IPv4 检测
- 支持 `addWord / removeWord / addWordAllow / removeWordAllow`
- 只输出原始命中结果 `RuleCoreHit`

这一层**不做**：

- 分类
- 风险打分
- 处置策略
- Agent 干预
- 人审反馈学习

### 2. Rule Annotation Layer

组件：`RuleCategoryAnnotator`

职责：

- 根据项目维护的 overlay 分类词典，对命中词做标签补充
- 无法识别分类的，标为 `UNKNOWN`
- URL / 联系方式类启发式标记为 `CONTACT_OR_URL`

注意：这层只做注解，不参与匹配。

### 3. Semantic Layer

组件：`SemanticJudgeService`

职责：

- 根据上下文进一步判断讽刺、影射、规避表达、边界语义
- 不修改第一层召回结果

### 4. Policy Layer

组件：`PolicyDecisionService`

职责：

- 综合规则召回和语义分数，输出 `PASS / REVIEW / REJECT`

### 5. Review + Agent / Memory Layer

组件：`AgentReflectionService`、`MemoryStore`、`SkillRegistry`

职责：

- 吸收人审反馈
- 给语义模型、词典运营、阈值调优提供建议
- 不直接篡改第一层核心匹配链路

## 为什么这样更符合要求

旧方案的问题是：分类词典本身就是规则引擎，导致第一层召回被项目定制词表“缩窄”。

新方案改为：

- 第一层 = 原生 `sensitive-word` 核心
- 项目词典 = overlay 增量词和标签体系
- 后续层 = 只消费结果

这样可以同时满足：

- 保留完整默认能力
- 保留性能
- 支持你自己的分类治理
- 与语义层 / Agent 层隔离


## 新增：语境 Skill 路由层

当前版本在第一层规则召回之后增加了一个“语境 Skill 路由器”，用于根据 `scene / bizType / recentMessages / replyToText / roomTopic / contextTags` 选择 GAMING、TRADING_PLATFORM、SOCIAL_PLATFORM 三大检测环境（并保留 GENERAL 兜底），再交给语义判断器解释边界表达。
