### v2.5.0 更新内容

- **项目结构全面重构**：拆分为清晰的 `domain / data / hook (dexkit, ipc, pipeline) / net / util / ui` 分层架构，将原 540 行 `XiaoAiOpenAiModule` 解耦为轻量化入口与 4 个独立 Hook 管线，并引入强类型枚举（`Protocol` / `ThinkingLevel` / `BridgeMode` / `ThemeMode`）与统一状态编解码器（`HostStatusCodec`）。
- **DexKit 与稳定性加固**：
  - 精简 `HookLocator` 检索样板代码，移除冗余 `usedFallback` 逻辑；
  - `DexKitCache` 写入升级为跨进程文件锁 + 临时文件原子替换，避免进程异常终止导致缓存损坏；
  - 手动触发 DexKit 扫描增加并发重入保护；
  - 修复只读 `RemotePreferences` 场景下旧版配置自动迁移可能抛出的写入异常；
  - `ThinkingParamsHook` 改用 `WeakHashMap` 关联配置对象并同步保留 `anthropicForceTempOne` 回退值。
- **体验与接口修复**：
  - 连通性测试同步携带全局提示词替换参数，并完整支持 OpenAI Responses API 的 `output[].content[].text` 响应摘要解析；
  - 提供商远程模型列表新增关键字筛选，删除提供商增加二次确认弹窗；
  - 修复温度小数输入过程中被提前格式化重置的问题；
  - 优化 `XposedService` 监听持有方式以避免 Activity 泄漏，并新增 GitHub Actions 自动编译与单元测试 CI。
