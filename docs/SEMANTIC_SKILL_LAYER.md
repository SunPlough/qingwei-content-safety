# 第二层第一步：语境 Skill 路由语义层

## 目标

不改第一层规则召回，只在它之后新增一层“语境 Skill 选择器”。

## 设计原则

- 第一层继续负责高召回；
- 第二层第一步只做：**选择检测环境 + 解释边界表达**；
- 不让后续语义层反向污染第一层规则核心。

## 当前环境 Skills

- `FamilyLifeEnvironmentSkill`
- `GamingEnvironmentSkill`
- `SocialCommunityEnvironmentSkill`
- `ReviewEducationEnvironmentSkill`
- `CommerceMarketingEnvironmentSkill`

## Memory

基于 `userId + scene + bizType` 存最近 5 次环境选择。

- 如果同一键最近连续落在同一种环境，当前环境得分会上调；
- 目前仅为轻量 in-memory 版本，后续可替换为 Redis / PostgreSQL。

## 下一步建议

- 把“傻福 -> 傻逼”这种环境特定映射，从硬编码迁移到环境知识库；
- 接入向量检索，给环境 Skill 增加“相似案例”证据；
- 将当前规则式 `ContextAwareSemanticJudgeService` 替换为小模型 + prompt 模板。
