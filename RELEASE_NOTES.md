### v2.6.1 更新内容

- **修复 Miuix 风格弹窗闪退**：
  - 将 `androidx.activity:activity-compose` 升级至 `1.13.0`（补齐 `ComponentActivity` 与 `ComponentDialog` 的 `NavigationEventDispatcherOwner` 实现），彻底解决 Miuix 风格下点击「添加提供商」、「编辑提供商」、「删除提供商」及桥接选择弹窗时触发 `IllegalStateException: No NavigationEventDispatcher was provided via LocalNavigationEventDispatcherOwner` 导致闪退的问题；
  - 优化 Miuix 弹窗内滚动布局权重（`.weight(1f, fill = false)`）与深色模式下 API Key 可见性切换图标着色，避免输入法弹出时遮挡底部「取消 / 保存」按钮。
- **Miuix 风格新增悬浮导航栏与液态玻璃效果**：
  - 在「设置 → 界面风格」中（选择 Miuix 时显示）新增 **悬浮导航栏** 与 **液态玻璃效果** 独立开关，支持实时生效、持久化保存及 JSON 配置导入/导出；
  - 集成 `top.yukonga.miuix.kmp:miuix-blur:0.9.4`，开启液态玻璃后为顶栏与底栏提供实时毛玻璃模糊与高光边框；同时开启悬浮导航栏与液态玻璃时，启用支持实时折射、色散、重力旋转高光与阻尼拖拽滑块的液态玻璃悬浮胶囊导航栏；
  - 保持 `minSdk = 26` 兼容，Android 8–12 设备自动安全回退至轻量半透明毛玻璃样式，不触发高版本 Shader 或传感器调用。
