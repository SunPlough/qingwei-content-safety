# 第一层规则系统升级说明

本版目标：**不改写 `sensitive-word` 引擎本身的默认能力与性能前提下，补齐常见规则逃避问题。**

## 升级点

1. **多视图文本预处理**
   - NFKC 归一化
   - 去除零宽/格式控制字符
   - 常见 Unicode 混淆字符折叠
   - 项目内谐音/别名映射
   - 联系方式别名归一（如 wx/vx/qq/tg 等）
   - 去除空格/标点/分隔符后的紧凑视图

2. **保留 isolated sensitive-word core**
   - `SensitiveWordBs` 仍是第一层原生规则核心
   - 默认词库保留
   - 自定义词典只做 overlay
   - `enableEmailCheck / enableNumCheck / enableUrlCheck / enableIpv4Check` 继续开启
   - `wordTag` 继续作为第一层原生标签输出

3. **结构化规则增强**
   - 联系方式前缀 + 账号 ID
   - 群号 / 手机号 / 邮箱 / 域名
   - 导流意图词 + 联系方式 token 的组合
   - 分隔规避（如 `v x 1 2 3 4 5 ...`）

## 调试建议

- 先用浏览器页 `http://localhost:8080/` 测 `仅规则层`
- 重点观察 `recallVariants`、`coreHits`、`hitsByCategory`
- 如果需要扩词，请优先补 `dict/ad_spam.txt` 与 `dict/homophone-map.properties`
