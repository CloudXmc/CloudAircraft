# 1.0.9 修改前检查

目标：Luminol/Folia 1.21.11、BetterModel 3.5.1 和 3.7.1、CraftEngine 26.9.2。

|分类|入口与调用链|当前上下文 → 拥有者|跨界数据|结束与清理|规则|
|---|---|---|---|---|---|
|must_fix|leave 指令 → Bukkit.leaveVehicle → manager.dismount → BetterModel HitBox.dismount|玩家区 → 机体/乘客共同所属区；目前延迟解绑可能已分区|UUID、座位编号；不得异区读取玩家|先经 BetterModel 解绑；原版先解绑的路径必须清理 BM 缓存；防旧回调清理新乘坐|1/2/6/7/8|
|must_fix|原版潜行下机 → EntityDismountEvent → 下一 tick 核验 → BM 乘坐状态及机体 pilot/occupants 清理|玩家事件区 → 玩家区/机体区|UUID、载具 ID；核验取消状态和实际载具|一次清理；离线、死亡、机体退休复用相同终止路径|1/2/6/7/8|
|suggested_fix|机体 tick → BM mountedHitBox 缓存检查|机体区|UUID 与 BM 乘坐记录|原版解绑后仅检查缓存不足；补充原生乘坐核验，禁止异区访问玩家|6/8|
|uncertain|原始 bbmodel → 转换模型 → BM 三角网格 → 客户端|构建时纯文件；无 Bukkit 活对象|几何、纹理、动画快照|逐机记录缺面/重叠/透明纹理/动画与包引用；静态审查不能证明客户端无闪烁|8|
|must_fix|飞机管理界面 → MenuService/Listener → 原版槽位|玩家区|PlaneData 不可变快照|菜单关闭不保留 Inventory；交易仍经原有串行持久化路径|2/6/8|
|must_fix|Settings.reload → 原版 lang JSON/菜单与提示|启动或异步重载 → 不可变发布|只读翻译表|完整保留原版翻译文件；不将插件新增提示冒充模组原文|2/8|
|defer|其他插件模型报错、BetterModel 自身热重载线程问题|第三方内部|无|不在本次修改范围|6/8|

不新增用户列出的五种事件监听器。原始模组 Screen 的自由像素槽位及客户端 HUD 不能由 Bukkit 原生容器直接执行；须明确资源包适配的边界，不冒称完整客户端复刻。

用户最新约束：BetterModel 正式目标固定 3.5.1。默认 Maven/PowerShell 类路径已固定该 API；3.7.1 只保留历史参考，不作为当前验收目标。
