# 修改前检查（2026-11-20）

目标：Folia 1.21.11-14（529aabc）、BetterModel 3.7.1、CraftEngine 26.9.2、Java 25。

|级别|入口及完整链路|当前上下文→真正拥有者|跨界值|终止与清理|规则|
|---|---|---|---|---|---|
|must_fix|菜单点击→Maintenance/Cargo→AircraftManager.transact→PlaneStore.save→回调|玩家区→IO→机体区→玩家区|PlaneData 不可变快照；回调不得在玩家区直接修改异区机体|每机 busy 串行；写盘失败返还；关闭屏蔽旧回调|1/2/6/8|
|must_fix|右键放置→place→异步保存→spawn|玩家所属区→IO→同一区|坐标副本、物品副本、UUID|放置 ID 预留必须全路径释放；玩家拥有数量需要覆盖预先有 ID 的物品|2/6/8|
|must_fix|机体 tick→CollisionService.inspect/query→邻区→机体|机体区→目标区→机体区|坐标与布尔结果|每机只允许一个请求；超时重新检查；许可仅对相同扫掠包络有效|1/6/7/8|
|must_fix|机体受伤→damage→销毁提交→remove|事件区→IO→机体区|耐久/状态快照|落盘失败保持停止并重试，不允许零血飞机继续飞行|6/8|
|must_fix|菜单升级→upgrade→提交→刷新外观|玩家/机体同区→IO→机体区|升级映射|限制原版槽位数；武器安装成功更新对应挂点外观|2/6/8|
|suggested_fix|load→JSON→记录表；tick→autosave|IO；单写入器|只传快照|大小/身份/数值校验；有界队列；正常退出排空，不阻塞 Region|2/8|
|uncertain|onDisable→close→机体/BetterModel 清理|全局关闭→机体拥有者|最后快照及一次性清理闭包|服务端停止时调度器是否仍运行取决于核心时序；热卸载不作为受支持操作|6/8|
|uncertain|BetterModel HitBox.mount/registry.close|第三方内部执行上下文|仅在已确认相同拥有者时调用|需实际 Folia 验证；不能以 folia-supported 标志代替测试|6/8|
|defer|纯 Spigot 运行|本目标为 Folia/Paper|无|官方调度、输入、组件与 teleportAsync 需要 Paper 下游 API；不宣称纯 Spigot 可用|1/4|

没有注册 PlayerRespawnEvent、PlayerTeleportEvent、PlayerChangedWorldEvent、WorldLoadEvent、WorldUnloadEvent。用户提供的通用表并非所有 Folia 版本事实；本实现不依赖这些事件，不据此推断目标核心不存在相应 API。

现有源码、构建、模型转换均为本任务范围；不修改已有龙魂等武器包。插件自己的持久化不能与 Minecraft 的玩家存档构成跨文件原子事务；非正常断电窗口须单独记录，不作零损失承诺。
