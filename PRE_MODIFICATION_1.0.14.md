# 1.0.14 输入修改审查记录

目标：Folia/Luminol 1.21.11，BetterModel 3.5.1，CraftEngine 26.9.2。
用户授权：直接调整冲突键，仅改变输入、右键路由与操作提示。

| 分类 | 入口与链路 | 当前上下文 / 真正拥有者 / 跨界数据 | 清理与规则 |
|---|---|---|---|
| must_fix | PlayerInputEvent → AircraftControls.input → AircraftManager.dismount → ModelBridge.dismount → BM 官方 forceDismount → releaseSeat；原 Shift 同时承担下降和原生下马 | 当前玩家拥有者；骑乘时座位共享区域，manager 验证 base 与 player 所有权；飞行线程仍只接收不可变 ControlInput | 复用 aboard/inputs/occupants 清理；规则 2/6/8 |
| must_fix | PlayerInputEvent → AircraftManager.input → 飞行 tick → FlightPhysics；下降输入改读 isSprint | 玩家事件读取动作和视角，向飞机发布不可变输入快照 | input 随 releaseSeat/quit/close 清理，无新表；规则 2/6/8 |
| must_fix | PlayerInteractEvent、PlayerInteractEntityEvent、BM hitbox interaction 原本分别触发武器/菜单/上机 | 玩家事件在所属线程调用同一 AircraftControls.fire；BM 回调复用 wrapper 延迟至少 1 tick 后到玩家拥有者 | 无新任务、缓存或连接；规则 1/3/6/7/8 |
| must_fix | PlayerSwapHandItemsEvent → AircraftControls.menu → 原机载 GUI | 玩家拥有者；只在 aboard 存在时取消换手，F 打开菜单 | Listener 随停用注销；规则 6/8 |
| suggested_fix | 默认 messages/menus 与 README/安装说明仍有旧键位提示 | 配置层文本，不触碰原模组翻译 JSON 与 GUI 素材 | 部署只合并五项提示键 |
| defer | 原生 EntityDismountEvent 直接解绑在 BM 飞行座位上被拦截；初期曾尝试补发延迟请求 | 跨核心的取消结果不一致，增加延迟队列会扩大生命周期风险。最终移除补偿路径，保持事件防护，由 Shift 的真实 PlayerInput 入口同步调用 BM 显式接口 | 不新增延迟下机任务，无旧请求影响再次上机；规则 1/6/7/8 |
| defer | 模组 R/B/E/Alt 独立客户端输入 | 原版协议不提供这些自定义键；保留 leave/boost/manage 命令，按授权只适配可用原版动作 | 不伪造协议支持 |

共享集合 active/aboard/inputs 均 ConcurrentHashMap，新增控制服务不持有集合。最终没有新增输入历史、延迟任务或会话令牌。Shift+空格/Ctrl 同时按下时先下机，不向物理层写入额外油门。
本插件无规则 5 列举的五类事件监听。异步传送与调度包装保持现状；不在其他区读取玩家物品，不引入区域线程 IO 或同步等待。
