### v2.6.0 更新内容

- **超级小爱 8.2.90.11316 静态逆向验证**：逐项核验 `LLMConfig`、`ProviderCompat`、`DynLlmClient`、`OpenAIClient` / `OpenAIResponsesClient` / `AnthropicClient`、`AiModeManager`、`MiClawRoutingStrategy`、`FORCE_MAIN`、语音浮层与 `UiAgent` 等 8 个核心 Hook 目标，全部保持兼容（并补充 `component1..15` 读取回退）。
- **全新 Miuix ↔ Material 3 双风格界面与视觉打磨**：
  - 集成 **Miuix 0.9.4**（HyperOS 原生大标题、折叠顶栏、圆角卡片与 Preference 列表），支持在「设置 → 界面风格」中实时无缝切换 **Miuix / Material 3**，无需重启；
  - 新增自定义渐变矢量自适应应用图标，并修复手动切换深浅色主题时系统状态栏/导航栏图标未同步反色的问题；
  - 主页新增关键指标栏与未连接 `RemotePreferences` 提醒横幅；桥接页新增语音浮层未开启提示、可滚动搜索弹窗与延迟徽章；提供商页新增常用预设与 `LazyColumn` 远程模型列表。
- **稳定性、安全性与协议兼容修复**：
  - 修复 `DexKitCache` 嵌套 `FileChannel.lock()` 重入异常，改用唯一临时文件并支持按会话批量原子落盘；
  - 限制清除缓存/重新扫描 IPC 指令仅在宿主主进程执行，并修复客户端/宿主端空 Token 绕过校验的安全隐患；
  - 修复 Android 8.x (`minSdk 26`) 读取 `longVersionCode` 的 API 兼容问题；
  - `ThinkingParamsHook` 改为引用身份弱键避免相同配置冲突；OpenAI Responses 关闭思考时不再注入 `reasoning.effort = "none"`；Anthropic 扩展思考时自动移除冲突的 `top_p`；
  - 修复 `VoiceOverlayHook` 的 `WeakReference` 持有、可重试钩子注册与合成 Intent 清理 `queryOrigin`/`aiMemoryParam`；
  - 修复 `UrlUtils` 剥离带子路径代理 `/v1` 的问题，新增局域网/本地免 API Key 模型支持（含明文 HTTP 网络配置）；
  - 新增 JSON 配置导入/导出（自动排除本机 IPC Token），并内置 Gradle 8.13 Wrapper 与 CI `lintDebug` / `assembleRelease` 验证。
