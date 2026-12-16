## XiaoAiOpenAI v2.3.1 更新日志

### 问题修复
- **修复第三方模型模式下「记一记」不可用**：保留小爱原生记忆（`three_gesture_up` 三指上滑、`ai_physical_key` 实体快捷键、`favorite_auto_sync` 自动收藏、`com.miui.voiceassist.query&&memory` 记忆面板/页面、`aiMemoryParam`）及 `FORCE_MAIN` 原生路由，避免被拦截路由至 `miclaw_v2`。
- **新增路由单元测试**：补充 `RouteUtilsTest` 覆盖三指上滑记一记、记忆面板与普通对话路由场景。
