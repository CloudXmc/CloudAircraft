# 1.0.16 验证

Jar SHA256：`133870a590fff267d8b14a3fe7bc54b0d87c3168b0a392bcff51970982ffb1dc`。

47 项 JVM 回归通过；1.0.15 基线 6 项复现载体协议/Bukkit 事件均上机失败、模型入口可上机。最终版协议共 46 项：

- fixed-luminol-report.json：17 项。
- fixed-folia-report.json：17 项。
- restart-reserve-report.json：4 项。
- restart-verify-report.json：8 项。

两核心分别覆盖载体 INTERACT、Bukkit 事件、INTERACT_AT/INTERACT 成对交互只占一座、模型命中箱、潜行原 GUI、Shift 保持乘坐、右键座位/leave 与客户端乘客清理。潜行测试协议必须同时携带 sneaking=true；此前测试驱动发 false，已修正，未据此改动生产代码。

有驾驶员状态下真实停服重启，恢复仅一个载体和一个模型，旧乘坐记录消失、重新上机可用，移除后无旧 Registry。用户实际重叠画面未复现，仍 uncertain。本轮未进行图形客户端验收。
