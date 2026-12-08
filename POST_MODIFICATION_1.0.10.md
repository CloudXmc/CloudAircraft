# 1.0.10 三遍复查

目标为 BetterModel 3.5.1、CraftEngine 26.9.2、Folia 1.21.11-14 / 529aabc 与 Luminol 1.21.11。修改前链路和分类见 PRE_MODIFICATION_1.0.10.md。

## 第一遍：功能与范围

只改动油门自动点火、燃料输入与可见状态及必要的菜单/消息、双翼机表面转换；版本递增至 1.0.10。注册名、主类、命令、权限、配置键、公开 API 与持久化格式保留。原 GUI 图集和槽位分组保留；语言 JSON 与原模组逐字节一致。其他六种飞机模型没有本轮改动。

W 启动在机体 tick 内读取不可变 ControlInput，机体拥有者修改发动机/forwardHeld；向驾驶员提示经玩家实体调度。手动熄火不被持续按住 W 抵消。离座清理 forwardHeld，登机中立输入保留玩家真实方向。

燃料路径为玩家库存事件 → 取消原生转移 → local 检查玩家/机体同区与权限及 busy → 单次扣除 → 有界异步存储 → 机体实体回写 → 玩家实体消息及菜单刷新；失败沿用既有返还。物品活对象不传给存储线程。标题与工具提示共用实际容量公式。

## 第二遍：Folia 与性能

启动仅检测一次并缓存 Folia；调度全部通过 TaskScheduler，legacy BukkitScheduler 仅位于其非 Folia 分支。区域/实体调度至少 1 tick，无反射调度、同步 teleport 或跨区 Future.get/join 等待。

共享 active/aboard/inputs/occupants 和存储索引沿用并发集合；新增 forwardHeld 仅机体所属区访问。菜单 actions 属于单一玩家上下文；新增 Map 为不可变值或局部数据，不共享可变 HashMap。发动机提示只传消息键及实体调度目标，不从异区读取玩家位置/库存。

扫描没有 PlayerRespawnEvent、PlayerTeleportEvent、PlayerChangedWorldEvent、WorldLoadEvent、WorldUnloadEvent 监听器。未依据这些事件给出可用性结论。

覆雪用例在实际 Folia 1.21.11 核心测得 Material.SNOW.isSolid() 为 false，并通过新按键起飞；因此没有修改碰撞规则。用户地形是否存在其他实体/障碍仍不能由隔离平地用例排除。

## 第三遍：生命周期与资源

未新增永久任务、线程池或全局活对象缓存。离座/退出/实体退休/停用路径清理驾驶与输入状态，既有任务取消、Tracker 关闭、监听器及服务注销、有界存储关闭保持。所有新增燃料入口复用事务与 busy 保护，没有并行重复发放路径。

隔离 Luminol 和 Folia 均正常 stop、保存世界、退出。正式测试服更新只在正常关闭后进行，备份并保留 config.yml、recipes.yml 和 aircraft/，不安装测试驱动。

## 边界

本报告包含静态审查及有限隔离运行测试，不能证明任意长期并发或断电条件下绝无复制/崩溃/泄漏/死锁。folia-supported 只是加载声明。没有图形 Minecraft 客户端，实际缺面与动画/远距离闪烁仍需用户验收。BetterModel 内部标记的既有下机通知限定 3.5.1；升级前置后需重验。

用户要求的 Folia 官方调度、PlayerInputEvent 和 teleportAsync 属于 Paper 下游 API；不能同时承诺纯 Spigot 无 Paper API 兼容。此处明确采用官方 API 以满足 Folia 要求。
