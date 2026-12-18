# XiaoAiOpenAI (小爱多协议 AI 桥接)

一个基于 LSPosed (API 102) 与 Material 3 的超级小爱（`com.miui.voiceassist`）第三方大模型桥接模块，完全复用超级小爱内置的多协议客户端（`DynLlmClient`），支持 OpenAI Chat、OpenAI Responses 与 Anthropic Messages 协议。

## 主要特性

- **全新 Material 3 四栏界面**：采用 **主页 / 桥接 / 提供商 / 设置** 四栏导航，支持跟随系统 / 浅色 / 深色主题与 Monet 动态取色。
- **全内置兼容链路**：直接复用超级小爱内置 `DynLlmClient`，无需自建 HTTP/SSE 客户端，完整保留「记一下」、智控与 UIAgent 原生路由。
- **多协议与多提供商管理**：支持添加多个 API 提供商（`OpenAI Chat`、`OpenAI Responses` 与 `Anthropic`，含扩展思考 `thinking.budget_tokens` 与 `temperature=1.0` 自动校正），支持从 `/models` 一键拉取、关键字筛选勾选添加或手动添加模型 ID，删除前二次确认。
- **四模式独立桥接**：**语音 (Voice)**、**自动 (Auto)**、**快速 (Quick)**、**专家 (Expert)** 各自独立启用与配置（选择提供商、模型、思考强度 `off` / `low` / `medium` / `high`、温度与单模式连通性测试），新安装默认全部关闭直连官方。
- **全局提示词替换**：提供统一的全局提示词替换开关与自定义提示词输入，按模式路由生效，并在连通性测试中同步验证。
- **纯 DexKit + 原子跨进程缓存定位**：移除全部硬编码混淆路径，完全基于 DexKit 特征检索与带文件锁和原子写入的持久化缓存定位 Hook 点，主页支持一键手动扫描（防重入）、清除缓存与状态同步。
- **LSPosed 框架日志**：开启日志记录后直接输出至 LSPosed 框架日志，便于排查定位。

## 项目结构

```text
app/src/main/java/io/github/wahaya1122/xiaoaiopenai/
├── domain/          # 类型安全领域模型（Protocol / ThinkingLevel / BridgeMode / ThemeMode / ModuleConfig）
├── data/            # SharedPreferences 持久化、旧版配置迁移与统一 IPC 状态编解码器（HostStatusCodec）
├── hook/
│   ├── XiaoAiOpenAiModule.kt   # 轻量化 XposedModule 协调入口
│   ├── dexkit/                 # 纯 DexKit 定位器（HookLocator）与原子跨进程缓存（DexKitCache）
│   ├── ipc/                    # 宿主 IPC 广播通道（HostIpcBridge）与健康度注册表（IntegrityRegistry）
│   └── pipeline/               # 拆分独立的 Hook 管线（ModeRouting / VoiceOverlay / LlmPipeline / ThinkingParams）
├── net/             # 模型列表拉取与多协议连通性测试客户端（ApiClient）
├── log/             # LSPosed / Logcat 日志封装
├── util/            # URL 规范化、提示词与思考预算计算、原生路由保护工具
└── ui/              # Material 3 Compose 界面、无泄漏 Xposed 服务持有器与 IPC 客户端
```

## 使用说明

1. 安装模块并在 LSPosed / Vector 管理器中启用，勾选作用域 **超级小爱（`com.miui.voiceassist`）**，强行停止并重启超级小爱。
2. 在 **提供商** 页添加 API 服务商并拉取或手动添加模型。
3. 在 **桥接** 页开启全局总开关及需要接管的模式，选择对应的提供商、模型与思考参数，可使用单模式连通性测试验证接口可用性。
4. 如需排查问题，可在 **设置** 页开启日志记录并在 LSPosed 管理器日志中查看输出。

## 开源协议

本项目采用 [The Unlicense](LICENSE) 开源（公共领域完全自由授权，无任何使用、修改或分发限制）。
