# 1.0.17 验证

Jar SHA256：`3482b29c22f1e190288414a00d118852ce34f80e0bf877b8870dd4423c0a06ea`。

55 项 JVM 检查通过，包含旧档原子迁移、严格超期边界/ITEM 排除、所有复制保留时间、活动时间单调合并、删除幂等、迟到 ACTIVE 写拒绝、重载保留审计字段。

实际 BetterModel 3.5.1 / CraftEngine 26.9.2 两核心协议验证共 57 项：

- archives-luminol-report.json：23 项。
- archives-folia-report.json：23 项。
- restart-report.json：8 项。
- timer-report.json：3 项。

两核心分别验证档案查询、Tab、权限、占座续期、带乘客命令删除/载体清除、重复删除、八天过期、近期使用/乘客保护、事务忙碌跳过与重试、未加载世界记录、背包排除、错误 UUID。Luminol 正常 stop 后实际以 Folia 启动，已删除的记录/时间/原因仍在且没有恢复载体。定时测试使用同一个真实 IdleAircraftService 实现与官方调度器，测试专用实例将周期改为 10 秒、等待 12 秒，不执行 scan 指令，验证自动清除；随后恢复隔离配置。

探针只存在隔离服，测试用回拨时间/设置 busy 不进入业务 Jar 或正式服。协议客户端确认资源包不代表图形渲染验证。未据协议成功宣称原版 1:1 完成或残影画面已解决。
