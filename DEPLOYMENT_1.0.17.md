# 1.0.17 测试服部署记录

2026-11-22，测试服：C:/Users/VOS-User/Desktop/项目/测试服。

正常 stop 并确认旧 Java 退出后，备份旧 Jar 和全部 CloudAircraft 数据，仅更新 1.0.17 Jar、合并缺失的 idle-cleanup 与档案消息键。已隐藏启动 StartServer.bat，验证 Minecraft 1.21.11 / BetterModel 3.5.1 / CraftEngine 26.9.2 正常加载，CloudAircraft 无加载/存储异常，资源包工作流已上传成功。

19 个旧独立档案均已持久迁移，原字段逐项保留，新增创建/最后使用时间从本次升级起算，删除时间为 0，未自动删除旧机；200 个模型/资源源文件哈希不变，其他配置/语言不变。正式测试服未安装测试探针，RCON 配置不改。

备份：C:\Users\VOS-User\Desktop\项目\测试服\backups\CloudAircraft-before-1.0.17-20261122-213423

静态与协议验收见 TEST_REPORT_1.0.17.md；图形客户端显示未在本轮验收。此前重启双翼机重叠残影仍 uncertain，不宣称被本次修复。
