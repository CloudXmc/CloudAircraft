# 1.0.15 修改后三轮审查

基准：Folia/Luminol 1.21.11，BetterModel 3.5.1，CraftEngine 26.9.2。修改前链路见 PRE_MODIFICATION_1.0.15.md。

1. 功能与范围：仅修改本轮起飞碰撞链、选装子树显示、右键座位下机及限速链。W/S 原版地面推移与空中机头输入、FlightPhysics 公式保持；插件名、主类、命令、权限、存档字段与原 GUI/语言 JSON 保持。新配置不覆盖已有自定义数值。下机命令不受限速。原公共构造器变化属于内部服务注入；对外 AircraftAPI 未变。
2. Folia 与性能：一次缓存检测；调度统一 TaskScheduler 的官方 API，区域/实体至少一 tick；业务无 BukkitScheduler、同步 teleport、Future.get/join 或区域 IO/网络等待。方块形状只在拥有者读取，异区返回不可变数值 Box/Motion；按 chunk 分组，每次最多 8192 坐标，每架一份 pending、40 tick 超时，结果回机体后检查生命周期/请求编号/原点，只消费一次。限速 ConcurrentHashMap 每玩家固定四槽，锁内无 Bukkit；共享会话表与占用表沿用并发容器，临时 ArrayList/HashMap 为局部或玩家所属界面独占，无跨区并发写。碰撞形状查询保守冻结未知/未加载位置。逐形状临时数组属于有界短命分配，未为此扩大改动范围。
3. 生命周期与资源：新限速表只持 UUID/字符串/数值，退出 forget、停用 close，并拒绝停用后的迟到回调；不创建额外后台任务。碰撞查询复用 wrapper 生命周期，停用/实体退休不会应用回调，超时和 pending 数量有界；选装谓词不缓存骨骼。现有停用统一关闭 manager/scheduler/store、注销监听器，保留持久返还账本。

规则 5 事件扫描：本插件没有 PlayerRespawnEvent、PlayerTeleportEvent、PlayerChangedWorldEvent、WorldLoadEvent、WorldUnloadEvent 监听。无需对这些事件作不可用结论；一切事件/API 结论仅限目标 1.21.11 核心。规则 1 的 Folia 官方调度 API 按用户 Folia 硬要求使用，纯 Spigot 不承诺支持。

静态检查不等同真实服测试；运行证据单独列于 TEST_REPORT_1.0.15.md。folia-supported 仅允许加载，不证明完整兼容。原版 1:1 尚有历史差异，见原版还原对照表。
