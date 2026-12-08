# 1.0.9 三遍复查

目标固定为 BetterModel 3.5.1、CraftEngine 26.9.2、Java 25，服务端 Luminol/Folia 1.21.11。开发者 xWtree / CloudXmc。

## 第一遍：功能与范围

- 本次修改七机型模型、原版飞机库存/语言文件、下机完整调用链和发行构建依赖。插件注册名、主类、公开命令、权限、物品标识、机体数据格式保持不变。
- 下机：指令/EntityDismountEvent → AircraftManager → ModelBridge → BetterModel HitBox；原版先下机留下的同一条缓存只补通知一次。BM forceDismount 重入不再截获。普通可取消路径下一 tick 经实体调度执行；不可取消路径在原区仍共同拥有玩家/机体时同步记录。
- 原版飞机库存保留槽位类型/数量/分组与图集，适配原生格子并分页；不宣称逐像素复刻客户端 Screen。zh_cn/en_us 均与上游下载快照字节一致。
- 旧模型三角化审计无失败，因此“大部分缺失”的单一根因仍无法由无图形测试完全确认；本次原生表面转换消除该网格渲染依赖。离线轮廓、结构审查和资源引用检查提供转换完整性的证据。
- defer：用户原服其他插件错误、BetterModel 热重载异区访问日志、完整客户端 HUD/镜头、灾难断电时跨文件原子提交，不在本次修复范围。

## 第二遍：Folia 与性能

- 启动时 TaskScheduler 检测 Folia 一次并缓存，官方 API 调度。legacy BukkitScheduler 调用仅在 wrapper 的非 Folia 分支，业务无直接调用。
- 区域/实体调度至少 1 tick；已拥有上下文中的同步操作无需再安排调度。没有反射调度、Future.get/join 等待跨区结果。
- 原生离座事件拥有玩家；只有确认机体也归当前区时访问 Tracker/HitBox。异区清理只把 UUID 交回机体调度，不跨区读取玩家活状态。
- 主界面库存创建、点击、存取、升级拆装均在玩家事件/实体上下文，沿用原事务与 busy 保护。配置 IO 重载构建只读映射再发布；不将 Inventory 活对象交给异步任务。
- 共享 active/aboard/inputs/placing/occupants/store 索引使用 ConcurrentHashMap 或 concurrent set；配置发布为不可变快照。菜单 actions 的 HashMap 仅属于单一玩家上下文，无跨区迭代写入；局部 List/Map 不因 Folia 盲目替换。
- 本插件无 PlayerRespawnEvent、PlayerTeleportEvent、PlayerChangedWorldEvent、WorldLoadEvent、WorldUnloadEvent 的监听器，本次未增加这五类监听。
- 目标 Luminol/Folia 1.21.11 的 teleportAsync 默认保留乘客选项会拒绝传送仍在骑乘中的玩家；验证先离座再跨区，不把核心拒绝传送误报为插件清理失败。

## 第三遍：生命周期与资源

- 本次未新增永久任务、线程池或全局活实体缓存。下机清理 occupants、aboard、inputs、pilot 和发动机状态；延迟操作核验原飞机 UUID，避免旧回调清理新座位。
- 原有 Entity 退休/移除/停用路径取消 tick、关闭 Tracker、清理占用关系；onDisable 注销监听器/Services/Placeholder，关闭调度与有界存储写入器。
- 菜单 Holder 随 Inventory 生命周期存在，不加入全局缓存。类型和语言映射只在 reload 替换，键空间由配置限制。
- 隔离运行测试执行正常 stop 并核对保存全部世界及进程退出；用户正式测试服未改动。

## 仍需保留的边界

BetterModel HitBox.listener().handle 是公开但带 Internal 标记的入口；本次仅针对 3.5.1 的实际实现和运行结果负责。编译已固定 3.5.1，不要求升级到 3.7.1。静态审查不能证明永不复制、崩溃、泄漏或死锁；有限运行用例同样不能替代长期压力测试。没有图形 Minecraft 客户端，故缺面、远距离/转向/动画闪烁仍需用户加载新资源包后验收。

用户同时要求 Bukkit 原生与 Folia 官方调度；Folia scheduler、PlayerInputEvent、teleportAsync 使用 Paper 下游 API，因此不宣称纯 Spigot 兼容。folia-supported: true 仅为加载声明，不视为线程安全证明。
