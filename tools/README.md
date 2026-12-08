# 素材工具

最终 src/ 和 distribution/ 已生成，构建 Jar 无需再次转换。默认 build.ps1 / pom.xml 使用 BetterModel 3.5.1；依赖在 lib/，不会进入成品 Jar。

可选 Python 3 工具需 Pillow、NumPy、PyYAML。先运行 convert_aircraft_surface_models.py，再运行 fix_biplane_native_110.py；使用附带的 baseline-models-1.0.8.zip 重新生成七种模型；prepare_original_aircraft_gui.py 使用 original-gui-resources 中的上游图集、定义、译文生成槽位与资源；render_aircraft_audit_110.py 输出离线模型对比；verify_aircraft_111.py 校验最终资源、语言与 verification/client-pack.zip。后者仅适用于随源码附带的隔离服包，正式服必须自行生成。

history-through-1.0.8/ 保留历史脚本，路径以当时开发工作区为准。verification 中协议用例是开发证据，运行它们需单独的隔离服务器、测试驱动与本机 Node 依赖配置，不能直接放入生产服。测试驱动和 RCON 密码不随发行提供。离线预览不是 Minecraft 游戏截图。
