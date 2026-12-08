# 编译 API

本目录只用于编译，不会被打进 CloudAircraft.jar。运行时 Gson/MiniMessage 由 plugin.yml libraries 下载；Paper/Folia、BetterModel、CraftEngine、PlaceholderAPI 由服务器提供。Vault 为反射无关的存在性钩子，不需要编译 Vault API。

随源代码保留本次实际编译的依赖二进制以便离线重现；manifest.json 记录 SHA-256。BetterModel 为 MIT，CraftEngine 与 PlaceholderAPI 为 GPL 系列，Paper 为其上游许可组合，Adventure/Guava/Gson 为 Apache-2.0；二进制内可提取的许可位于 licenses/。相关源代码及上游链接见项目 THIRD_PARTY.md。

这些文件不是服务器插件安装清单，不要把整个 lib/ 丢进 plugins/。

compatibility/BetterModel-3.5.1.jar 仅用于单独的旧 API 编译检查，不参与默认 lib/* 类路径，避免和 3.7.1 的同名类混用。默认构建使用根目录的 3.7.1 API；实际两版运行验证见 TEST_REPORT_1.0.8.md。
