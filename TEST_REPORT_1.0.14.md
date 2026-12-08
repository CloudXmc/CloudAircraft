# CloudAircraft 1.0.14 验证

最终 Jar SHA256：`dfbe58df4e45af20d79be4bb56de2888187afee1e4e7b35ab415326a2afdad3a`。

JVM 回归 36 项通过。最终构建在 Folia 1.21.11-14 与 Luminol 1.21.11、BetterModel 3.5.1、CraftEngine 26.9.2 的隔离测试服上共通过 74 项协议检查。

- seats-folia351-report.json：16 项。
- keys-folia-report.json：21 项。
- seats-luminol351-report.json：16 项。
- keys-luminol-report.json：21 项。

覆盖 Ctrl 减油门/下降、Shift 与空格同时按下优先下机、机体/BM/客户端三方座位清理、重新上机和换座、退出/跨区清理、第三方取消的一致性、F 开原 GUI 不换手不扣弹、步行 F 正常换手、对空气/机体右键各开火一次、普通物品右键。

原版 GUI 布局和中英文 JSON 与修改前逐字节相同，Jar 内仅自有业务类。静态 Folia 三轮检查见 POST_MODIFICATION_1.0.14.md。协议客户端不渲染模型，本次不宣称完成图形客户端验收。
