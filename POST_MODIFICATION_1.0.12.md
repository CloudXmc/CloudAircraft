# 1.0.12 修改后三遍复查

目标 Folia/Luminol 1.21.11、BetterModel 3.5.1。修改前链路与分类见 PRE_MODIFICATION_1.0.12.md。按用户提供的 folia-plugin-dev 八条规则审查；这份静态记录与运行测试报告分开，不能互相冒充。

## 第一遍：功能与范围

本轮将错误的统一操控/速度模型改为基线原版七机型的数值控制，恢复原参数、升级计算、独立锅炉、助推及原版状态语言；删除 Shift 下机、自创常驻 HUD 和容器落地停稳条件。注册名、主类、指令/权限和旧配置键保留，版本递增至 1.0.12。菜单保持原版素材/语言；其他未还原的旧机制单列 defer，没有以“原版”名义继续隐藏。

PlaneData 增加可缺省 boilerFuel，并保留旧 17/18 参数构造器；FlightState、ControlInput 保留旧构造签名和基础访问器。旧总燃料仅进第一锅炉，不跨锅炉复制；嵌套记录复制为不可变集合，校验键数/载荷/数值边界。新增诊断 API 仅返回不可变数值记录。

must_fix 链路已处理：输入语义、数值积分、升级负乘正加、Shift 下机冲突、锅炉计数/利用率和非原版落地存取门槛。原材料补油在机体区预留 busy，构造不可变 next，由有界单写入器落盘后回所属实体区发布；失败不消耗实物，100 tick 后重试。沿用 GUI 出入事务，未开放未经完整事务适配的交换操作。

## 第二遍：Folia 与性能

启动通过 TaskScheduler 一次反射检测并缓存 Folia；未新增反射调度，业务无直接 BukkitScheduler。实体/区域最少 1 tick，传统调度只在 wrapper 非 Folia 分支。传送统一 teleportAsync，无跨 Region 同步 Future.get/join 或 Region 文件/网络等待。

FlightPhysics/FlightEnvironment/AircraftProperties/BoilerState 仅处理不可变数值/集合。机体 tick 及燃料读写归机体实体；模式、食物、角度、背包归玩家实体。跨区只传 ControlInput/PlaneData/数值，lookPending 限制每机体一个在途采样。饥饿消耗累积后交玩家区，并重验 aboard 与创造模式；无异区 Player 读写。天气从机体所属世界上下文采样，碰撞只访问拥有的块，不可拥有部分走已有区域查询。

active/aboard/inputs/occupants/放置索引/存储索引为并发结构；共享配置/升级表/存档集合发布后只读；HashMap/ArrayList/HashSet 的剩余用法为局部构造、单玩家菜单所有者或随后转不可变快照，未发现本轮新增共享可变非线程安全集合。原版 JSON 树在注册表构建后不再修改。

全插件扫描未发现 PlayerRespawnEvent、PlayerTeleportEvent、PlayerChangedWorldEvent、WorldLoadEvent、WorldUnloadEvent 监听器，因此没有对它们作事件可用性结论。用户规则与实际核心源码有冲突时应以目标核心为准，本轮没有靠这五种事件实现功能。

## 第三遍：生命周期与资源

未新增线程池、永久缓存或无限等待。存储队列有界，读档索引上限 100000；会话输入随退出/离座/退休/停用清理。Tick 可取消，wrapper 在关闭时拒绝新任务；在途保存回写检查 open/closed。重复任务和模型 tracker 沿用关闭路径，监听器/服务/Placeholder 注销，存储只完成已提交 IO，不在 tick 线程等待落盘。

onDisable 使用依赖 BetterModel 的官方实体调度完成拥有者清理（依赖晚于本插件关闭），不使用反射或原始线程。正式部署要求正常停服并备份，不热卸载。新锅炉格式回退必须恢复备份 aircraft/，不能直接交旧版解释。

## 明确保留的限制

defer：GUI 异种直接交换、机载数字键/双击、Slime 阻尼和保守碰撞、中心流体采样、旧维修/伤害/掉落/武器/配方/所有权扩展，详见还原对照表。原模组自定义按键/独立相机/任意像素 Screen 的客户端限制另列，不把可实现的业务差异推给协议。

uncertain：保护插件和 BetterModel 所有伤害转发组合、长期多 Region 压测、断电时玩家与机体两套文件事务，未完成证据覆盖；不承诺零复制/零泄漏的绝对证明。图形客户端视觉验收同样未执行。

用户同时要求原生 Bukkit 与 Folia 官方调度；后者及 PlayerInputEvent/teleportAsync 依赖 Paper 下游 API，明确不承诺纯 Spigot。所有通过结论仅限本次受测核心/API 版本，升级后重验。
