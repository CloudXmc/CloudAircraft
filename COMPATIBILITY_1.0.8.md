# 1.0.8 修改前兼容检查

目标：用户日志中的 Luminol 1.21.11-DEV（2026-11-20 构建）、BetterModel 3.5.1、CraftEngine 26.9.2、Java 25；并保留原 Folia / BetterModel 3.7.1 验证路径。

|分类|入口及完整链路|当前上下文 / 所有者|跨界值|终止与清理|命中规则及处理|
|---|---|---|---|---|---|
|must_fix|BetterModel 启动模型扫描 → 读取 ca_*.bbmodel → ModelElement 类型解析 → 拒绝 bounding_box → AircraftManager 无法找到 renderer|前置模型加载线程；本插件仅提供静态 JSON，不在此处访问区域实体|只读模型配置|加载后由 ModelBridge 和机体生命周期管理|功能兼容；将机体交互盒转为两个版本均支持的 b_ 骨骼及无贴图 cube，保持原盒坐标和独立身份|
|suggested_fix|编译 → 引用 BetterModel API → 运行于 3.5.1|编译期 / 无 Bukkit 活状态|class 文件|无新增运行任务|确认同一业务源码可针对 3.5.1 API 编译，不以编译成功代替运行验证|
|defer|/bettermodel reload → BetterModel EntityManager.reload → registry.reload → 模型装备映射 → 村民 offHand → 异步线程访问所属区实体|Folia Async Scheduler Thread #7 → 村民所属 Region|第三方直接传递活实体|由第三方模型注册表管理|规则 6/8；日志调用栈无 CloudAircraft，且实体为村民。不能修改无关插件或伪称飞机模型转换会修复该错误|
|uncertain|Not a JSON object: null|日志无调用栈，无文件路径|未知|未知|证据不足，不归因到 CloudAircraft，不盲改服务器其他资源|
|defer|XiaoMengMaid 迁移提示、ArcMenu 主菜单未配置|其他插件入口|不适用|由对应插件管理|不属于本次飞机兼容修复范围|

只修改本任务工作区的机体静态素材、发行版本和说明；不改用户测试服的前置、世界、配置或活动进程。现有 TaskScheduler、事务和生命周期代码保持原有执行路径；修复不新增监听器或调度入口。
