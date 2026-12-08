# 素材转换参考

asset-conversion-history/ 保留本次转换流程中的参考脚本，存在工作区路径和增量处理步骤，不是可直接一键重跑的构建入口。不要直接运行覆盖最终模型。

交付的 distribution/ 内 bbmodel、贴图及配置为最终可编辑源；构建插件仅执行项目根目录 build.ps1 或 Maven，均不需要重跑素材转换。上游原始素材位于 upstream/immersive.zip。
