# 本轮实现说明

## 1. 三种 Skill 神经语言模型
- 游戏：gaming
- 交易平台：trading_platform
- 网络社交平台：social_platform

## 2. 参数简化
前端/接口只保留：
- text
- skill
- context

训练参数放在后端 `application.yml`：
- epochs
- batch-size
- learning-rate
- embedding-dim
- max-seq-len
- dataset-dir
- asset-dir
- model-dir

## 3. 模型隔离方案
采用“共享标签体系 + Skill 独立模型文件”的方案：
- 优点：故障隔离强、便于单独重训、便于对不同平台单独加强训练
- 联系：共享数据格式、共享训练脚本、共享标签空间与 GUI

## 4. 训练控制
- 开始训练
- 重置后训练
- 加强训练
- 重置模型
- 重置模型+资产

## 5. 双界面模式
- moderation：检测台
- training：训练台
- dual：双入口页
