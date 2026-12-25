### v2.7.0 更新内容

- **新增 AI 智控（UIAgent）第三方视觉模型接入（方案一）**：
  - 拦截超级小爱 `UIAgentControlAppRunner.controlApp` 入口，在「桥接」页独立开启与配置（支持 OpenAI Chat / OpenAI Responses / Anthropic Messages 多模态 VLM，提供提供商、模型、思考强度、温度、坐标系 `NORM_1000 / NORM_1 / IMAGE_PIXEL`、最大步数、步间延迟、截图压缩、无障碍节点参考、执行状态浮窗与自定义提示词配置，支持单通道连通性测试与 JSON 配置备份恢复）；未开启时 100% 放行官方原生智控。
  - 复用超级小爱宿主特权原语执行截屏、触控、滑动、按键、应用启动与面板收起；内置支付/密码/验证码/应用锁等敏感场景自动暂停接管护栏、防死循环检测与悬浮一键停止胶囊。
- **纯 DexKit 智控原语定位加固**：
  - 将智控入口与 6 组宿主原语定位全部升级为优先按未混淆方法签名精确匹配（含 `UIAgentScreenShotUtil`、`InputMethodHelper`、`UIAgentInputEventUtils`、`LaunchApp`、`UIAgentTaskUtils`、`UiManagerBridge`），修复部分设备提示「AI 智控原语未就绪」的问题，并在主页状态诊断卡片展示原语就绪详情。
- **文本输入多级可靠注入**：
  - 升级为 4 级真实结果校验注入链：无障碍 `ACTION_SET_TEXT`（含可见可编辑节点扫描）→ HyperOS 3+ `ContentCatcherManager`（`insertTextForCatcher` / `injectTextToDisplay`，自动解析前台/双开 UID）→ `AIInputTextManager`（通过自定义 Binder 校验 `onHandleTextView` 真实布尔结果）→ 聚焦等待重试 → 剪贴板 + `ACTION_PASTE` / `Ctrl+V` 兜底；点击输入框后的聚焦等待延长至 `550ms` 并刷新前台包名，大幅提升搜索页/WebView/自定义输入框场景的输入成功率。
- **已安装应用「名称=包名」目录提示与强约束 `open_app`**：
  - 会话启动时动态查询并缓存设备已安装可启动应用，内置 70+ 常用应用及小米系统应用中英文别名映射；在首步、桌面界面或启动失败时向模型注入精简「名称=包名」映射表（任务相关应用置顶），系统提示词强约束优先直接通过 `open_app` 填包名启动应用而非在桌面翻页找图标；`launchApp` 支持包名/标签/别名多级解析并延长冷启动等待至 `1300ms`。
