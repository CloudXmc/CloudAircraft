# 1.0.17 修改前审查

目标 Folia/Luminol 1.21.11，BetterModel 3.5.1，CraftEngine 26.9.2。需求：每机独立档案、指令删除、超过 7 天无人使用自动清除。

| 分类 | 入口与完整调用链 | 当前上下文/真实拥有者/跨界值 | 清理及规则 |
|---|---|---|---|
| must_fix | PlaneStore.load/save → PlaneData 时间元数据 → atomic write/publish | 单 IO 写入器持纯数值/不可变快照；旧档第一次迁移以当前时间起算并原子落盘，重启不重新计时 | 有界 IO 队列与现有 close；删除使用 DELETED 墓碑、串行写入拒绝后续旧 ACTIVE 覆盖；规则 2/8 |
| must_fix | records/info/delete → 独立档案命令服务 → manager.delete → 玩家/机体拥有者清理 → 存档删除标记 → models.close/base.remove | 指令入口 player/global，仅 UUID 与 immutable snapshot 过界；机体 busy CAS 防并行事务；未加载机体删除通过 UUID 门控防 restore，实体访问仅实体 scheduler | 删除失败解除门控、成功 retained DELETED 档案防复活；停用不提交旧快照覆盖墓碑；规则 1/2/6/7/8 |
| must_fix | idle global timer → async immutable snapshot筛选 → 每批最多50 → manager.delete(id,cutoff) → 拥有者重新校验 | 后台只计算时间/UUID；不持 Inventory，不因自然移动续期；当前乘客/实际交互/驾驶续期，忙碌事务/已占座保护 | 定时任务经 wrapper，close 门控迟到回调；不阻塞异区/IO，最长一次限量50；规则 1/2/6/7/8 |
| must_fix | mount/local/input tick → usedAt → autosave/transaction → metadata | 只由机体拥有者更新 data/last，跨线程只读不可变 last；使用时间必须单调、变换复制不丢失 | 不增加 Player/Entity 全局缓存，退出不持乘客引用；规则 6/8 |
| uncertain | 上轮重启后双翼机残影 | 已查独立记录与隔离 stop/restart 无复现，不是本轮查档删除已证明能修复的根因 | 本轮保持记录，不推测性删同位置不同 UUID；本次只实现显式授权清除 |

删除只在管理员显式命令或已启用的超期策略下执行，清除机体及其附属库存且不掉落/退款，保留档案审计。自动清理仅 ACTIVE；背包 ITEM、DESTROYED 和 DELETED 不纳入。旧档从升级时开始七天宽限。完整公共旧构造器保持重载兼容；新增字段/指令/配置有中文说明。无规则5所列事件监听。
