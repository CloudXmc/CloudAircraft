# 第三方来源与许可

CloudAircraft 实现作者：xWtree / CloudXmc（https://github.com/CloudXmc）。本次实现和改编素材按 GPL-3.0-only 分发，完整许可见 LICENSE。

|项目|来源|用途/许可|
|---|---|---|
|Immersive Aircraft|https://github.com/Luke100000/ImmersiveAircraft ，分支 1.21.1|Luke100000 / Conczin 及贡献者；GPL-3.0-only；飞机、武器、物品图标、GUI、翻译、配方及参数参考|
|BetterModel 3.5.1 / 3.7.1|https://github.com/toxicity188/BetterModel|toxicity188；MIT；官方模型/座位 API，1.0.9 默认编译引用为 lib/BetterModel-3.5.1.jar，3.7.1 历史参考位于 lib/compatibility/|
|CraftEngine 26.9.2|https://github.com/Xiao-MoMi/craft-engine|Xiao-MoMi 及贡献者；GPL-3.0；物品/配方 API|
|Paper/Folia API 1.21.11|https://github.com/PaperMC/Paper 、https://github.com/PaperMC/Folia|上游 Bukkit/Spigot/Paper 许可组合；官方调度、输入、实体 API|
|PlaceholderAPI 2.11.6|https://github.com/PlaceholderAPI/PlaceholderAPI|GPL-3.0；可选变量 API|
|Adventure 4.26.1|https://github.com/KyoriPowered/adventure|Apache-2.0；MiniMessage 与组件|
|Gson 2.11.0|https://github.com/google/gson|Apache-2.0；JSON 存储|
|Guava 33.3.1-jre|https://github.com/google/guava|Apache-2.0；API 类型依赖|
|SnakeYAML 2.2|https://bitbucket.org/snakeyaml/snakeyaml|Apache-2.0；Bukkit 配置 API 编译依赖|

改动记录：cloudaircraft 命名空间；嵌入原贴图；清理零面积/无贴图面，规范网格顶点；引擎变量动画转换为循环骨骼动画；新增原座位、武器挂点骨骼与染色层；旗帜以原版物品展示；原灰色 GUI 图集与槽位分组适配原生容器、字体位移及大货仓分页；共 27 个配方，其中货运飞船配方改为零件，其余导入原定义。原模型未作为自行原创作品署名。

源代码包的 upstream/ 保留本次下载的 Immersive Aircraft、BetterModel、CraftEngine 对应源码快照和原许可；这些 API 并不打入 CloudAircraft 成品 Jar。lib/manifest.json 记录实际编译二进制 SHA-256，lib/licenses/ 保存可提取的附带声明。Minecraft 服务端本体及测试世界不随发行包分发。

版本提醒：源码快照为下载时分支内容；本次二进制集成测试使用版本以 TEST_REPORT.md 为准，不把分支名当成精确发行标签。

1.0.8 使用 b_ 骨骼与无贴图 cube 替代新版专用 bounding_box，保留原交互盒几何；新增兼容验证以 TEST_REPORT_1.0.8.md 为准。未修改或重新分发用户的 Luminol 服务端核心。

1.0.9 将保留的原网格面按其真实 UV 尺度栅格化为贴图薄方块，合并相反重合面并清理备选 LOD/引擎层，保留几何轮廓、原动画和座位/机体交互盒；详见 MODEL_AUDIT_1.0.9.json。zh_cn.json、en_us.json 为下载快照中 145 键原文，字节未改动。运行时下机通知涉及 BetterModel 公开但标注 Internal 的 listener.handle API，本次正式目标与运行验证版本为 3.5.1。

1.0.10 双翼机将原 97 个轴向矩形面按原始 UV 重建为 42 个原生表面方块，取消该机型的图集重烘焙与逐面旋转；原造型、纹理及动画来源不变。BetterModel 正式目标仍为 3.5.1。

1.0.11 改动服务端机载槽位输入、燃料储存/消耗、飞行输入与模型受击适配；原模型、GUI 图集、原版语言文件沿用 1.0.10，未新增声称原创素材。

1.0.12 从此前保留的 ImmersiveAircraft-1.21.1 快照改编 AircraftEntity/AirplaneEntity/Rotorcraft/AirshipEntity/QuadrocopterEntity/GyrodyneEntity/BambooHopperEntity/InventoryVehicleEntity/EngineVehicle 的数值公式，随包保留原飞机与升级 JSON；指纹见 ORIGINAL_BASELINE.json。原版配方、GUI、模型的其余差异见本版对照表，不声称完整 1:1。Folia 1.21.11 原生燃料表仅开发时从核心读取数值，发行代码不包含 NMS/反射查询；导出证据见 VANILLA_FUEL_BASELINE_1.21.11.json。
