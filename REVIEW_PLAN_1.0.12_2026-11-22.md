# 1.0.12 继续审查：范围与复现前记录

目标 Folia/Luminol 1.21.11、BetterModel 3.5.1；核对已有 1.0.12 业务代码及原模组快照。本轮用户要求继续审查，不覆盖正在运行的测试服、不修改业务代码或发布新版本。仅新增隔离服审查探针、复现脚本和报告；探针不随成品分发。

| 分类 | 待核对入口与链路 | 当前上下文 / 真正拥有者 | 边界值 / 清理 | 规则与证据需求 |
| --- | --- | --- | --- | --- |
| must_fix | 容器存取 → transact → busy；伤害事件 → incomingDamage → damage | 玩家与机体共同区域，IO 单写入器；机体区扣血 | 不可变 next；busy 在玩家回调后释放 | 规则 8；damage 在 busy 时直接丢弃伤害，计划用有界 IO 延迟复现 |
| must_fix | GUI weapon:N → AircraftSlotInventory.put → refreshVisuals / WeaponService.fire | 共同拥有区；挂点生成在所属区域 | slots 保留位置，upgrades 仅数量；无额外长期资源 | 功能；两个消费者仅依种类/数量重建位置，计划验证非首槽射击 |
| must_fix | tick → FlightEnvironment → FlightPhysics.step → engine smoothing | 机体实体区 / 相同拥有者 | water/submerged 纯快照 | 功能；原模组使用 isInWater，插件传入 isUnderWater，需区分半浸水与全浸水 |
| must_fix | tick → PlaneData.at | 机体实体区 / 相同拥有者 | y 只允许绝对值 <=4096 | 初始假设为 tick 停止；Folia/Luminol 实测否定永久停止。实际为越界期间逐 tick 报错，跳过燃料、位置快照及自动保存；回落后恢复 |
| must_fix（原 uncertain） | 输入预留 → 存储失败 → 玩家调度 retired | 玩家/机体 → IO → 玩家或退休回调 | 在线回调返还，退出后仅清 busy，无物品补偿 | 规则 8；Folia/Luminol 均已复现：真实 Shift 存入 1 钻石，写盘失败前退出，重登背包及货仓均无此物 |
| defer | 原版维修/伤害/武器、GUI 交换、载体碰撞等既有差异 | 各自所属实体区 | 以源码和旧版差异表为依据 | 原版还原待办；本轮不混入大规模重写 |

测试中的反射仅用于独立探针读取被审查版本的私有会话及人为延迟 IO，不是向成品增加反射调度。IO 等待设上限、仅阻塞隔离服的存储工作线程；Region 不阻塞。所有 Bukkit 状态仍在实体所属区访问，测试结束停止隔离服并恢复旧探针文件。
