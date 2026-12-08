# CloudAircraft 1.0.13 测试服部署记录

已于 2026-11-22 正常停服后部署并重新启动。

- 测试服：`C:/Users/VOS-User/Desktop/项目/测试服`
- 插件：CloudAircraft 1.0.13；BetterModel 3.5.1；CraftEngine 26.9.2；Luminol 1.21.11。
- Jar SHA-256：`178adf4021d6360f66e3201c909d5b765c6e792a234f5599099a9ddf4c738826`，与经过隔离回归的发行 Jar 相同。
- 13 条飞机记录、全部插件配置及 200 个飞机资源文件保留，部署复制前后哈希已核对。
- 已确认插件启用、服务器状态查询正常、返还日志目录初始化，资源包生成/验证/压缩/上传完成；本次启动未发现 CloudAircraft 错误。
- 旧 Jar 和插件数据备份：`C:\Users\VOS-User\Desktop\项目\测试服\backups\CloudAircraft-before-1.0.13-20261122-142933`，含 before-update.zip、installation.json、runtime-verification.json。
- 未安装测试探针或在用户世界生成测试实体；此处为部署和启动核验，功能回归范围见 TEST_REPORT_1.0.13.md。
