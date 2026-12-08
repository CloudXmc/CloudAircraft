# 1.0.10 修改前检查

目标固定 BetterModel 3.5.1、Luminol/Folia 1.21.11。用户反馈：燃料扣除后界面无燃料状态、不能起飞、双翼机闪烁或贴图异常。原测试服目前正在运行，不热卸载、不写活动飞机存档。

|分类|入口与完整链路|当前上下文 → 真正拥有者|边界值|终止与清理|规则与措施|
|---|---|---|---|---|---|
|must_fix|body interact → mount → PlayerInputEvent → input snapshot → aircraft tick → engine → physics|玩家区 → 机体区|ControlInput 不可变值、玩家 UUID|离座/退出时清输入与启动边沿；无新增任务|1/2/6/7/8；上一版去除按钮但不自动启动，正常操作无法仅凭提示起飞；按 W 的新按下边沿自动启动，仍保留 engine 指令|
|must_fix|manage GUI → boiler click/backpack click → MaintenanceService.fuel → transact → owner callback → menu refresh|InventoryClickEvent 玩家区，同区机体；异步仅保存 PlaneData|物品快照、数值状态|成功刷新、失败在玩家区返还；禁止取消事件后沿用原生自动转移|2/6/8；补燃料值、可见煤图标及说明，支持光标燃料点燃料槽和 Shift 背包燃料|
|suggested_fix|aircraft tick → actionbar|机体区 → 玩家区|字符串/数值快照|已有 HUD 周期与机体生命周期一致|6/7/8；基础 HUD 增加发动机与燃料状态，不新增永久定时器|
|must_fix|原模型97个轴向矩形面 → 1.0.9旋转烘焙薄片 → BetterModel3.5.1固定变换/原生模型|构建期文件|顶点、原 UV、原纹理|无运行任务|改为原 UV 原生方块，闭合面重建方块，剩余共面面统一；对最终实际导出包再次校验。不能仅凭离线预览断言游戏内已消除闪烁|
|uncertain|模型实际图形显示 → 闪烁|客户端/资源包图形渲染|当前包 hash、生成模型|最终仍须图形客户端验收|本机无可操控图形验收，不将协议/离线检查等同游戏画面|
|defer|实际测试服中其他插件的启动警告|其他插件|无|不修改其配置/世界|不属于这次修复|

UI 保留原图集与原槽位位置，不恢复自创管理按钮阵列。所有新提示放在菜单/消息配置中，原版 lang JSON 不改。所有共享集合与活对象访问沿用 Folia wrapper 与拥有者检查；不增加五种受限制事件监听。
