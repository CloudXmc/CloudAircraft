# 1.0.11 修改前检查

目标 Folia/Luminol 1.21.11、BetterModel 3.5.1。用户反馈 GUI 操作偏离原模组、只能滑行、无法摧毁。遵循用户提供 folia-plugin-dev 全部八条规则。

|分类|入口与完整链路|当前上下文/真正拥有者|跨边界数据|终止清理/规则|
|---|---|---|---|---|
|must_fix|InventoryClick/Drag → MenuListener → 槽位事务 → PlaneStore → 机体回写 → 玩家回写|库存事件玩家区，local 核验共同拥有机体；存储仅异步|不可变 PlaneData、编码物品；不传异步 Inventory|沿用 busy/rollback，输出在玩家实体；规则1/2/6/7/8。改为光标放入/取出与 Shift 路由，取消功能选择式输入|
|must_fix|PlayerInput/Move → 不可变 ControlInput → owner tick → FlightPhysics → velocity|玩家快照 → 机体区|按键/角度数值|原输入退出清理；规则6/8。现有空格+.15被向下相机速度抵消，增加显式抬升优先并测试俯视角度|
|must_fix|BetterModel HitBoxDamagedEvent → 空回调 → NMS delegate → Bukkit damage|BM 目标版本上下文待核验，回机体实体；玩家模式在玩家拥有者取快照|伤害数值/攻击者 UUID 与模式|只处理一次并取消原 delegate，避免重复伤害；规则1/6/7/8。创造立即损毁，生存扣耐久|
|suggested_fix|boiler 槽 → 燃料存储 → 机体 tick 消费|GUI共同拥有者；tick机体区|编码燃料与数值燃料|新增兼容缺省 slots 数据；储存成功后仅消费一份，无无限任务；规则2/6/8|
|uncertain|用户当前视角/地形/第三方保护 → 只能滑行|尚未获得实际输入与实时实体轨迹|隔离服基线曾可离地，不可替代本次条件|追加真实按键俯视及地面碰撞测试；不宣称已复现所有环境|
|defer|其他插件警告与 BetterModel 实现源码|第三方|只读|不改前置，不热重载|

本次不新增五种受限制事件。数据升级保持旧构造器与字段兼容，新增字段允许缺省；只在正常停服后部署，不修改活动飞机文件。GUI保留原图集与槽位分组，原版语言 JSON 不改。

追加检查：
- must_fix：骑乘转头包 → 核心更新玩家角度但可能无 PlayerMoveEvent → aim 输入快照；每两个机体 tick 由 wrapper 向玩家取角度快照，AtomicBoolean 限制每机体最多一项在途任务，退休回调释放标记，无同步等待（规则2/6/7/8）。
- must_fix：原生 DragEvent → 核心在取消后恢复旧光标，事件内扣除会被覆盖。改为取消后至少 1 tick，重验原光标、Holder、拥有者、busy，再执行完整事务；避免输入仍在光标而货仓已写入导致复制（规则6/7/8）。
