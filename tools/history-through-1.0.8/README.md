# 素材转换参考

asset-conversion-history/ 保留本次转换流程中的参考脚本，存在工作区路径和增量处理步骤，不是可直接一键重跑的构建入口。不要直接运行覆盖最终模型。

交付的 distribution/ 内 bbmodel、贴图及配置为最终可编辑源；构建插件仅执行项目根目录 build.ps1 或 Maven，均不需要重跑素材转换。上游原始素材位于 upstream/immersive.zip。

1.0.8 增加 convert_aircraft_legacy_hitboxes.py，展示本次 bounding_box 到 b_ + cube 的确定性转换；最终 bbmodel 已转换完成，无需再次转换。脚本路径按开发工作区组织，独立使用前须调整输入根目录。
