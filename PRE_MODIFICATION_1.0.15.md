# 1.0.15 修改前审查

目标 Folia/Luminol 1.21.11、BetterModel 3.5.1、CraftEngine 26.9.2。授权：修复起飞与初始配件显示，右键当前座位下机，增加弹幕/指令/操作限速。

| 分类 | 入口与完整链路 | 线程上下文/真实拥有者/跨界数据 | 终止清理、规则 |
|---|---|---|---|
| must_fix | place/restore → spawn → refreshVisuals → ModelBridge.weapon → Tracker.update(togglePart, name.withChildren)：BM 3.5.1 的空分组没有 display，action 返回 false 后不会把 predicate 传给子树，选装件仍显示 | 全链在机体拥有者；BM 组名是模型数据。改用每个可渲染骨骼向上匹配祖先名，不依赖空组 action 返回值 | 不缓存骨骼或 Bukkit 对象；规则 6/8 |
| uncertain | PlayerInput → ControlInput → tick → FlightPhysics → CollisionService → setVelocity：用户实际地形无法起飞 | 玩家事件发布不可变输入；物理和碰撞在机体所属区；异区查询经 wrapper 返回布尔值 | 起飞根因待实际协议/地形测试，不猜改升力参数；规则 1/6/7/8 |
| must_fix | BM HitBoxInteractAtEvent → wrapper.entity(player) → 比较当前 mountedHitBox → dismount：右键当前座位下机；Shift 不再下机 | BM 回调只捕获 hitbox id/飞机 UUID，经至少 1 tick 回玩家所属区再核对模型、原生座位与占用者 | 无延迟退出队列；同次交互去重避免挂上立即弹下；规则 1/6/7/8 |
| must_fix | AircraftCommands.execute → 子指令；GUI click/drag → 事务；交互 → place/mount/menu/fire；TextService.send / flight tick → ActionBar | 玩家入口在所属区；限速表只收 UUID、字符串键和单调时钟数值，不持活对象；锁内不调用 Bukkit | ConcurrentHashMap，每玩家固定槽位；退出/停用清表；reload 使用最新配置，不起后台线程；规则 2/6/8 |

限速范围仅本插件。持续移动/视角输入不设冷却；原生 GUI 双击/拖动协议必须保留事件组装逻辑，完整操作才计限速，禁止半路扣物。下机留可靠安全通道，限速拒绝不能变成提示刷屏。不引入全服命令或聊天拦截。
全量共享集合检查以现有 ConcurrentHashMap 为基础；新增缓存只持在线玩家 UUID，退出与停用显式清理。无规则 5 所列五类事件监听。业务不调用旧调度、不做同步传送、区域线程不阻塞网络/IO。

已复现并转为 must_fix：在用户附近复制地形 (557.5,102,-1034.5) 上，空格输入 jump=true、油门/引擎均达 100%、有煤，飞机停在 Y=100.867，速度被持续清零。现有 CollisionService 将整片 radius×radius×2 包络用方块 isSolid 判定，一旦下探撞到侧下方土块即同时清 XYZ；还用中心单点判地面。原版 Entities.java 主实体 Biplane 仅宽1.75/高0.85，VehicleEntity.move 调 super.move 逐轴裁剪，additionalShapes 用于射弹/渲染而非这片实心立方体。
修复链：place → 原尺寸包围盒空间校验；tick → 机体脚印向下小距离裁剪得到 grounded；FlightPhysics 原公式 → 逐轴 voxel shape 裁剪 → setVelocity → 回写纯数值速度。新增不可变 Box/Motion 和有限机型尺寸表，不改升力/推力系数。
Folia 边界：同区直接收集方块碰撞形状；跨区把有限坐标分组经 wrapper 至少一tick取数，返回 List<Box> 数值快照后回飞机实体；每架最多一份 pending 请求，有期限、停用/退休门控。任何未知/未加载区域保持停住，不强读邻区。规则1/2/6/7/8；新增任务复用旧collisionPending生命周期，无等待/锁内Bukkit/IO。
