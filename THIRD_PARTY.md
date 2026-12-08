# 第三方来源与许可

CloudAircraft 实现作者：xWtree / CloudXmc（https://github.com/CloudXmc）。本次实现和改编素材按 GPL-3.0-only 分发，完整许可见 LICENSE。

|项目|来源|用途/许可|
|---|---|---|
|Immersive Aircraft|https://github.com/Luke100000/ImmersiveAircraft ，分支 1.21.1|Luke100000 / Conczin 及贡献者；GPL-3.0-only；飞机、武器、物品图标、GUI、翻译、配方及参数参考|
|BetterModel 3.5.1 / 3.7.1|https://github.com/toxicity188/BetterModel|toxicity188；MIT；官方模型/座位 API，3.5.1 兼容编译引用放在 lib/compatibility/|
|CraftEngine 26.9.2|https://github.com/Xiao-MoMi/craft-engine|Xiao-MoMi 及贡献者；GPL-3.0；物品/配方 API|
|Paper/Folia API 1.21.11|https://github.com/PaperMC/Paper 、https://github.com/PaperMC/Folia|上游 Bukkit/Spigot/Paper 许可组合；官方调度、输入、实体 API|
|PlaceholderAPI 2.11.6|https://github.com/PlaceholderAPI/PlaceholderAPI|GPL-3.0；可选变量 API|
|Adventure 4.26.1|https://github.com/KyoriPowered/adventure|Apache-2.0；MiniMessage 与组件|
|Gson 2.11.0|https://github.com/google/gson|Apache-2.0；JSON 存储|
|Guava 33.3.1-jre|https://github.com/google/guava|Apache-2.0；API 类型依赖|
|SnakeYAML 2.2|https://bitbucket.org/snakeyaml/snakeyaml|Apache-2.0；Bukkit 配置 API 编译依赖|

改动记录：cloudaircraft 命名空间；嵌入原贴图；清理零面积/无贴图面，规范网格顶点；引擎变量动画转换为循环骨骼动画；新增原座位、武器挂点骨骼与染色层；旗帜以原版物品展示；灰色 GUI 图集适配六行原生容器与字体位移；共 27 个配方，其中货运飞船配方改为零件，其余导入原定义。原模型未作为自行原创作品署名。

源代码包的 upstream/ 保留本次下载的 Immersive Aircraft、BetterModel、CraftEngine 对应源码快照和原许可；这些 API 并不打入 CloudAircraft 成品 Jar。lib/manifest.json 记录实际编译二进制 SHA-256，lib/licenses/ 保存可提取的附带声明。Minecraft 服务端本体及测试世界不随发行包分发。

版本提醒：源码快照为下载时分支内容；本次二进制集成测试使用版本以 TEST_REPORT.md 为准，不把分支名当成精确发行标签。

1.0.8 使用 b_ 骨骼与无贴图 cube 替代新版专用 bounding_box，保留原交互盒几何；新增兼容验证以 TEST_REPORT_1.0.8.md 为准。未修改或重新分发用户的 Luminol 服务端核心。
