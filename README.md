# XiaoAiOpenAI (小爱多协议 AI 桥接)

一个基于 LSPosed (API 102) 的超级小爱（`com.miui.voiceassist`）第三方大模型桥接模块，完全复用超级小爱内置的多协议客户端（`DynLlmClient`），支持 OpenAI Chat、OpenAI Responses 与 Anthropic Messages 协议，并已针对超级小爱 **8.2.90.11316** 完成静态逆向验证。

## 主要特性

- **双风格界面（Miuix ↔ Material 3）**：内置 **Miuix 0.9.4（HyperOS 原生大标题与圆角）** 与 **Material 3（Material You）** 双套组件设计，在「设置 → 界面风格」中一键实时切换，无需重启应用；Miuix 风格额外提供**悬浮导航栏**与**液态玻璃效果**（Android 13+ 实时折射/毛玻璃/阻尼拖拽滑块，低版本自动回退半透明样式）开关；支持跟随系统 / 浅色 / 深色与 Monet 动态取色（状态栏/导航栏图标自动反色）。
- **全内置兼容链路**：直接复用超级小爱内置 `DynLlmClient`，无需自建 HTTP/SSE 客户端，完整保留「记一下」、智控与 UIAgent 原生路由。
- **多协议与本地/局域网模型**：支持添加多个 API 提供商（`OpenAI Chat`、`OpenAI Responses`、`Anthropic` 及 **Ollama / vLLM / One-API 等局域网免 Key HTTP 服务**），内置一键预设、`/models` 拉取（`LazyColumn` 流畅筛选）与手动添加模型 ID。
- **AI 智控（UIAgent）第三方多模态 VLM 接入**：可选拦截超级小爱 `controlApp` 入口，接入 OpenAI Chat / Responses / Anthropic 视觉模型并复用宿主截屏/触控/启动特权原语；支持 4 级真实结果校验文本注入（无障碍 / HyperOS 3+ ContentCatcher / AIInputTextManager / 剪贴板粘贴兜底）、已安装应用「名称=包名」目录提示与强约束 `open_app`、敏感页面自动暂停接管护栏及悬浮一键停止胶囊（未启用时放行官方原生智控）。
- **四模式独立桥接**：**语音 (Voice)**、**自动 (Auto)**、**快速 (Quick)**、**专家 (Expert)** 各自独立启用与配置（提供商、模型、思考强度 `off` / `low` / `medium` / `high`、温度与单模式连通性测试），新安装默认全部关闭直连官方。
- **配置备份与恢复**：支持将全部配置导出/导入为 JSON（自动排除本机 IPC Token），方便换机与重装恢复。
- **纯 DexKit + 批量原子缓存**：基于 DexKit 特征检索与无重入文件锁 + 唯一临时文件批量原子写入缓存定位 Hook 点，主页提供健康度卡片、关键指标统计、一键扫描（主进程独占防竞态）与清除缓存。
- **安全与兼容性加固**：严格的 IPC 广播 Token 校验、Android 8.x `versionCode` 兼容、Responses 关闭思考不注入无效 `reasoning`、Anthropic 扩展思考自动剔除冲突 `top_p`、子路径代理 `/v1` 保留。

## 项目结构

```text
app/src/main/java/io/github/wahaya1122/xiaoaiopenai/
├── domain/          # 类型安全领域模型（Protocol / ThinkingLevel / BridgeMode / ThemeMode / UiStyle / ModuleConfig）
├── data/            # SharedPreferences 持久化、旧版迁移、JSON 导入导出与状态编解码器（HostStatusCodec）
├── hook/
│   ├── XiaoAiOpenAiModule.kt   # 轻量化 XposedModule 协调入口
│   ├── dexkit/                 # 纯 DexKit 定位器（HookLocator）与批量原子缓存（DexKitCache）
│   ├── ipc/                    # 主进程独占且 Token 加固的 IPC 通道（HostIpcBridge）与健康度注册表
│   ├── pipeline/               # 拆分独立的 Hook 管线（ModeRouting / VoiceOverlay / LlmPipeline / ThinkingParams）
│   └── uiagent/                # AI 智控第三方 VLM 循环、宿主原语执行器、应用包名目录与状态浮窗
├── net/             # 模型列表拉取与多协议连通性测试客户端（ApiClient）
├── log/             # LSPosed / Logcat 日志封装
├── util/            # URL 规范化（含局域网识别）、提示词与思考预算计算、原生路由保护工具
└── ui/              # Miuix + Material 3 双风格自适应组件库、四栏界面与 IPC 客户端
```

## 构建与使用

- **本地构建**：仓库已内置 Gradle 8.13 Wrapper，可直接运行 `./gradlew testDebugUnitTest lintDebug assembleDebug`。
- **使用说明**：
  1. 安装模块并在 LSPosed / Vector 管理器中启用，勾选作用域 **超级小爱（`com.miui.voiceassist`）**，强行停止并重启超级小爱。
  2. 在 **提供商** 页添加 API 服务商（支持预设与免 Key 本地/局域网地址）并拉取或手动添加模型。
  3. 在 **桥接** 页开启全局总开关及需要接管的模式，选择对应的提供商、模型与思考参数，可使用单模式连通性测试验证接口可用性。
  4. 在 **设置** 页可实时切换 **Miuix / Material 3** 界面风格、导出/导入配置备份或开启 LSPosed 框架日志。

## 开源协议

本项目采用 [The Unlicense](LICENSE) 开源（公共领域完全自由授权，无任何使用、修改或分发限制）。
