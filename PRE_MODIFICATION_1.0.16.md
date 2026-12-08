# 1.0.16 修改前审查

目标：Folia/Luminol 1.21.11、BetterModel 3.5.1、CraftEngine 26.9.2。

| 分类 | 入口和完整链路 | 当前上下文、真实拥有者、边界数据 | 生命周期与规则 |
|---|---|---|---|
| must_fix | PlayerInteractEntityEvent → AircraftListener.entity → AircraftControls.riderInteraction → on-foot operation 成功并返回 false → AircraftListener.entity 再次 operation 被拒绝 → mount 永远不可达 | Bukkit 事件在玩家拥有者；entityId 读被交互实体 PDC，mount.local 核对机体拥有权；限速只携 UUID/时钟，纯数值锁内无活状态 | 同一次完整动作只消费一次冷却；不新增队列、缓存或任务；规则 6/8，功能回归 |
| defer | 模型命中箱 → BM 回调 → wrapper.entity(player) → 同一个 riderInteraction → mount | 至少 1 tick 回玩家拥有者，传入飞机 UUID/命中箱 int，不新增跨区状态 | 此入口已只检查一次冷却，保留；本轮补充交叉回归，规则 1/6/7 |
| uncertain | 用户实际点击的是否载体入口 | 正式服无逐点击调试日志；不将静态发现当成用户全部症状的证明 | 在隔离真实目标核心复现载体协议与 Bukkit 事件路径，部署后由实际客户端最终确认 |

修改范围仅删除载体入口多余的第二次限速，不关闭限速、不调整飞行、配件、GUI 或下机方式。版本递增至 1.0.16，公共接口/命令/配置不变。现有并发集合、调度 wrapper、退出/停用清理沿用，不新增资源。现有插件无规则 5 所列五种事件监听。
