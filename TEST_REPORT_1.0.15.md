# CloudAircraft 1.0.15 验证

最终 Jar SHA256：`d4ee9d527c94a71d78464423b4266bfdc0e02beb048b595108ad5916b55157a7`。

47 项 JVM 回归通过，覆盖碰撞尺寸/逐轴裁剪/薄方块和限速并发、冷却、关闭/退出清理。最终构建在隔离 Luminol 与官方 Folia 1.21.11-14 @529aabc，BetterModel 3.5.1、CraftEngine 26.9.2 上通过 119 项协议检查。

- terrain-fixed-report.json：5 项（Luminol 1.21.11 / BetterModel 3.5.1 / CraftEngine 26.9.2; copied user terrain）。
- focused-report.json：32 项（Luminol 1.21.11 / BetterModel 3.5.1 / CraftEngine 26.9.2）。
- native-luminol-report.json：38 项（Luminol 1.21.11 / BetterModel 3.5.1）。
- edges-folia-report.json：12 项（Folia 1.21.11-14 / BetterModel 3.5.1 / CraftEngine 26.9.2）。
- focused-folia-report.json：32 项（Folia 1.21.11-14 / BetterModel 3.5.1 / CraftEngine 26.9.2）。

实际地形副本重现旧版油门/引擎均满但原地卡住；修复版只按空格，从 Y=99 爬升超过 Y=111。平地生存起飞、1600 tick 煤燃烧、GUI 燃料/货仓/升级/拖放、创造/生存损毁和残骸防重复领取共 38 项。两种核心各 32 项覆盖七机型空配件隐藏、装备/拆卸子树显示、原生右键上机/座位下机、手持弹药不误射、Shift 减油门、客户端乘客移除和命令突发限速。

官方 Folia 另 12 项验证：实际半砖和栅栏形状在正确高度裁剪；异区直接取样保持未知，通过区域调度在远方区块边界返回数值结果；GUI 连发 12 次仅提交一次、冷却后可取回原 8 个煤；聊天与弹幕连发仅发送一次、冷却后恢复；生存空格起飞。

未修改 FlightPhysics 公式和原 GUI/语言 JSON，逐字节对比通过，Jar 无依赖类打包。完整三轮静态检查见 POST_MODIFICATION_1.0.15.md。协议测试不渲染画面，不据此承诺模型画面零闪烁或全部 1:1 还原。
