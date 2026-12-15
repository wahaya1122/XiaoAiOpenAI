# XiaoAiOpenAI (小爱多协议 AI 桥接)

一个基于 LSPosed (API 102) 与 Miuix 的超级小爱 (`com.miui.voiceassist`) 第三方大模型桥接模块，完全复用超级小爱内置的多协议客户端（`DynLlmClient`），支持 OpenAI Chat、OpenAI Responses 与 Anthropic Messages 协议。

## 主要特性

- **全内置兼容链路**：直接复用超级小爱内置 `DynLlmClient`，无需自建 HTTP/SSE 客户端。
- **多协议支持**：支持 `OpenAI Chat`、`OpenAI Responses` 与 `Anthropic`（含扩展思考 `thinking.budget_tokens` 与 `temperature=1.0` 自动校正）。
- **分模式独立配置**：支持 **自动 (Auto)**、**专家 (Expert)**、**快速 (Quick)** 三种模式独立配置模型、协议、Base URL、API Key、温度与思考强度（`off` / `low` / `medium` / `high`）；自动模式支持「官方 / 跟随快速 / 跟随专家 / 独立自定义」策略。
- **系统提示词定制**：支持「保留官方 / 追加 / 前置 / 完全替换」四种模式。
- **设置页入口注入**：在 **超级小爱 -> 我的 -> 设置** 中注入配置入口。
- **模块完整性检测与日志**：内置多策略 Hook 定位器（主路径 + 结构降级）、跨进程 Hook 状态检测面板与可开关的运行日志。

## 开源协议

本项目采用 [The Unlicense](LICENSE) 开源（公共领域完全自由授权，无任何使用、修改或分发限制）。
