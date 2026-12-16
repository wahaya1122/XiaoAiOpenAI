# XiaoAiOpenAI (小爱多协议 AI 桥接)

一个基于 LSPosed (API 102) 与 Material 3 的超级小爱（`com.miui.voiceassist`）第三方大模型桥接模块，完全复用超级小爱内置的多协议客户端（`DynLlmClient`），支持 OpenAI Chat、OpenAI Responses 与 Anthropic Messages 协议。

## 主要特性

- **全新 Material 3 四栏界面**：采用 **主页 / 桥接 / 提供商 / 设置** 四栏导航，支持跟随系统 / 浅色 / 深色主题与 Monet 动态取色。
- **全内置兼容链路**：直接复用超级小爱内置 `DynLlmClient`，无需自建 HTTP/SSE 客户端，完整保留「记一下」、智控与 UIAgent 原生路由。
- **多协议与多提供商管理**：支持添加多个 API 提供商（`OpenAI Chat`、`OpenAI Responses` 与 `Anthropic`，含扩展思考 `thinking.budget_tokens` 与 `temperature=1.0` 自动校正），支持从 `/models` 一键拉取模型列表勾选添加或手动添加模型 ID。
- **四模式独立桥接**：**语音 (Voice)**、**自动 (Auto)**、**快速 (Quick)**、**专家 (Expert)** 各自独立启用与配置（选择提供商、模型、思考强度 `off` / `low` / `medium` / `high`、温度与单模式连通性测试），新安装默认全部关闭直连官方。
- **全局提示词替换**：提供统一的全局提示词替换开关与自定义提示词输入，按模式路由生效。
- **纯 DexKit + 跨进程缓存定位**：移除全部硬编码混淆路径，完全基于 DexKit 特征检索与带文件锁的持久化缓存定位 Hook 点（`9/9`），主页支持一键手动扫描、清除缓存与状态同步。
- **LSPosed 框架日志**：开启日志记录后直接输出至 LSPosed 框架日志，便于排查定位。

## 使用说明

1. 安装模块并在 LSPosed / Vector 管理器中启用，勾选作用域 **超级小爱（`com.miui.voiceassist`）**，强行停止并重启超级小爱。
2. 在 **提供商** 页添加 API 服务商并拉取或手动添加模型。
3. 在 **桥接** 页开启全局总开关及需要接管的模式，选择对应的提供商、模型与思考参数，可使用单模式连通性测试验证接口可用性。
4. 如需排查问题，可在 **设置** 页开启日志记录并在 LSPosed 管理器日志中查看输出。

## 开源协议

本项目采用 [The Unlicense](LICENSE) 开源（公共领域完全自由授权，无任何使用、修改或分发限制）。
