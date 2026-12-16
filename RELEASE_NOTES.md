## XiaoAiOpenAI v2.3.0 更新日志

### 稳定性与兼容性
- **Anthropic 思考参数校验**：注入 `thinking.budget_tokens` 时自动校验并抬升 `max_tokens > budget_tokens`，避免 400 报错；新增「Anthropic 思考时强制 `temperature = 1.0`」开关，兼容第三方兼容端点。
- **抗混淆 `LLMConfig` 访问器**：新增 `LlmConfigAccessor`，优先使用稳定的 Kotlin getter 方法与类型校验构造器，降低宿主更新重混淆导致的崩溃风险。
- **状态隔离与并发安全**：抽离 `VoiceOverlayRouter`，通过一次性 Token 关联语音转文本请求并在普通文本请求时清理残留状态；`ThinkingParamsHook` 改用容量 256 的线程安全 LRU 映射，避免并发下全量清空丢失上下文。
- **DexKit 持久化缓存**：新增 `DexKitCache`，按宿主 APK 指纹在宿主私有目录缓存降级扫描结果，冷启动直接反射命中，大幅提升启动速度。
- **统一 URL 规范化**：新增 `UrlUtils` 供模块与 `ApiTester` 共用，修复缺少 `/v1` 的完整端点 URL 拼接路径错误的问题。

### 安全与隐私
- **密钥与传输加固**：API Key 输入框默认掩码并提供「显示/隐藏」切换；`AndroidManifest.xml` 禁用 `allowBackup` 与全局明文流量，通过 `network_security_config.xml` 仅允许 `localhost` / `127.0.0.1` 明文调试。
- **IPC 鉴权与防超限**：启用随机 `ipc_token` 校验宿主状态与日志广播，防止外部应用越权触发或窃听；限制 IPC 回传日志大小（最多 120 条 / 48 KB），避免 `TransactionTooLargeException`。

### 代码结构与工程化
- 拆分 `XiaoAiOpenAiModule` 与 `MainActivity` 为独立职责模块；版本号统一引用 `BuildConfig.VERSION_NAME`。
- 新增未保存修改退出确认弹窗（`BackHandler`），抽离主要中文界面文案至 `strings.xml`。
- 新增 `UrlUtilsTest`、`PromptUtilsTest`、`ModuleConfigRoutingTest` 单元测试，并在 GitHub Actions 构建发布前自动执行。
