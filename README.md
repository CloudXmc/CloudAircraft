# CloudAircraft

当前发行版 1.0.10：有燃料时按 W 自动点火，管理界面显示可见燃料槽及当前/容量；普通燃料点击、Shift 点击与光标加油均进入同一事务。双翼机恢复原 UV 原生方块，减少独立旋转表面。历史改进：七种飞机使用原生薄方块/平面呈现原模型，清理重叠 LOD、气囊染色层和四轴引擎备选层；修复原版下机后 BetterModel 乘坐记录残留。飞机库存改用原模组槽位类型、数量和图集，附原版中英文语言文件。更新方法见 更新说明-1.0.10.md，验证边界见 TEST_REPORT_1.0.10.md。

Immersive Aircraft 的服务端玩法适配，开发者 xWtree，组织 https://github.com/CloudXmc 。沿用原模组翻译、飞机造型与纹理、物品图标、配方和灰色 GUI 图集。模型/资源/代码按 GPL-3.0-only 分发；上游署名保留。

## 环境

- 已选目标：Folia 1.21.11-14 / 529aabc。
- Java 25（目标 BetterModel 3.5.1 API 使用 Java 25 字节码）。
- BetterModel 3.5.1、CraftEngine 26.9.2，均为必需前置，单独安装；正式目标锁定 3.5.1，不要求升级。
- PlaceholderAPI、Vault 可选，预留联动；未绑定付费经济玩法。

只给原版客户端提供服务端玩法和资源包，不需要安装 Fabric/Forge。Paper 非 Folia 调度路径已实现；纯 Spigot 不在本次兼容承诺内，因为 Folia 调度、原生输入和 teleportAsync 依赖 Paper 下游 API。此处遵循用户规则中“官方调度 API”要求，不能同时宣称完全无 Paper API。

## 安装

1. 正常关闭服务器。安装对应版本 BetterModel 与 CraftEngine。
2. 将发行包 `plugins/` 合并进服务器同名目录。不要覆盖前置插件的完整配置，不要安装源代码中的 lib/。
3. 启动，等待 BetterModel 输出 `Plugin is loaded`、CraftEngine 加载 27 个 items / recipes。
4. CraftEngine `resource-pack.merge-external-zip-files` 应包含 `BetterModel/build.zip`；官方 26.9.2 默认已包含。保留服务器其他已有合并项。
5. 执行 `/ce reload pack`，等待生成、验证、压缩成功。使用 CraftEngine 的资源包分发，让玩家加载生成包。
6. `/aircraft` 打开飞机列表；`/aircraft catalog` 查看全部物品及可点击的配方预览。

BetterModel 的跟随实体隐身设置可保持默认。本插件通过 Tracker 隐藏载体，不给载体设置 Bukkit 隐身，以避免飞机整体消失。

发行包提供独立测试服生成的客户端资源包用于预览；正式服请由自己安装的 CraftEngine/BetterModel 重新生成，防止自定义物品编号与其他资源包冲突。

## 玩法

7 种飞机：双翼机、飞艇、货运飞船、固定旋翼机、四轴飞行器、竹制浮筒飞机、战斗飞艇（具体译名以原 zh_cn 为准）。工作台零件合成，右键地面组装；普通右键飞机登机，潜行右键管理。机主可锁定、信任玩家、回收与维修。

飞行：有燃料时新按下 W 自动启动发动机，持续按 W 加油门，空格爬升；W/S 油门，A/D 转向，鼠标朝向，空格爬升，低头下降，Shift 下机。悬停机型可垂直升降；旋翼机不消耗燃料。原版客户端按键和镜头与模组不同，服务端采用这些可用输入。

手持箭、火药、TNT 右键分别使用重型十字弩、旋转机炮、炸弹舱。需要安装对应武器及 `cloudaircraft.combat` 权限（默认 OP）；一个武器槽可驱动原模组的多个对称挂点。原版箭代替模组专用炮弹，TNT 实现投弹，默认关闭 PVP 与方块破坏。

飞机界面保留原模组的燃料、升级、武器、染色、旗帜和货仓槽位分组。打开管理界面后直接点击背包燃料即可加油，也可 Shift 点击燃料或用光标燃料点击煤图标；显式选中货仓可把煤作为货物存放。其他材料先点击目标槽位，再点击玩家背包中的材料装入；已安装升级/武器右键拆卸返还。11 种升级均有服务端作用：加速/速度/油箱/省油/机体抗伤/降落减伤/陀螺仪稳定/仪表和 HUD。累计等级占用升级槽；武器占用独立武器槽。发动机可用 /aircraft engine 手动切换，关机后需松开并再次按 W 才会自动启动；锁定、维修、换座及回收使用原有指令。

货仓按原模组容量分页（含货运飞船 80 格、战舰 66 格），点击玩家背包存入整堆，点击货仓取出整堆。存取、维修、升级、染色、回收要求停稳。旗帜按原版物品渲染并保存图案；染色只作用于模型中原有 colored 层。烟花助推持续 5 秒，消耗一枚烟花火箭。损毁后从飞机列表取回持久化残骸中的货物和部件。

## 指令和权限

主指令 `/aircraft`，别名 `/plane`、`/ca`，所有子指令含补全。

|指令|用途|
|---|---|
|menu / list|我的飞机|
|catalog / help|原配方预览 / 操作|
|manage / engine / cargo / fuel / upgrade / pack / repair / lock `[UUID]`|管理 / 发动机 / 货仓 / 燃料 / 升级 / 回收 / 维修 / 上锁|
|trust / untrust `[UUID]` `<在线玩家>`|增删信任名单|
|seat `[UUID]` `<1–6>`|切换座位，1 为驾驶员|
|boost / banner / recover `[UUID]`|助推 / 手持旗帜安装 / 残骸领取或身份物品补发|
|fire `[UUID]` `<heavy_crossbow/rotary_cannon/bomb_bay>`|机载武器|
|leave|下机|
|give `<在线玩家>` `<物品标识>`|管理员给予飞机/零件|
|reload|异步重载配置、消息、菜单和配方预览|

乘坐时可省略 UUID；地面管理从列表选择。`cloudaircraft.use` 默认所有玩家；`cloudaircraft.combat` 与 `cloudaircraft.admin` 默认 OP。给予飞机只给予身份物品，不能绕过放置上限。

PlaceholderAPI：`%cloudaircraft_owned%`、`%cloudaircraft_riding%`。API 从 Bukkit ServicesManager 获取 `AircraftAPI`，仅返回不可变记录。

## 配置与数据

插件首次生成带中文注释的 config.yml、messages.yml、menus.yml、recipes.yml，以及 lang/zh_cn.json、lang/en_us.json。两份 JSON 与下载的原模组语言文件逐字节一致；config.yml 的 language 支持 zh_cn/en_us，菜单中的 @翻译键引用这些文件。插件新增提示仍由 messages.yml 自行配置。所有展示消息走 MiniMessage，名称与 lore 取消斜体。配置重载影响新放置机体；已放置机体保留当前机型数值，回收再组装后更新。

每架飞机保存 `plugins/CloudAircraft/aircraft/<UUID>.json`，临时写入后原子替换，IO 在有界单写入器；相同身份不能重复生成活动机体。保存前扣除输入物品，保存成功才发放输出。玩家在取出过程中离线会返还货仓状态。损坏记录拒绝加载并保留原文件。

正常停服后备份玩家存档和 CloudAircraft 数据目录。两套存档不具备跨文件原子提交，强制结束进程、断电或磁盘故障仍有丢失/回滚窗口；没有声称完成这些故障条件下的零复制证明。不要热卸载插件或同时编辑活动飞机 JSON；支持正常停服更新和 `/aircraft reload`。

## 移植差异

这份产物是原版客户端可用的服务端适配，不是运行原模组 jar。

- 原模组的自定义客户端 Screen、自定义键位、第一人称镜头、客户端 HUD 画法无法由普通服务器插件直接复用。飞机界面沿用原图集和槽位定义，将自由像素槽位适配为原生箱子网格，大货仓分页；不是原客户端 Screen 的逐像素复刻。列表、图鉴和帮助使用普通原生容器。
- 七种飞机已核对原模型/转换模型的离线轮廓，所有座位与机体交互盒保留；离线对比与无图形协议测试不能证明真实客户端完全没有缺面或闪烁。四轴飞行器保留 engine_0 纹理，停用原模组交替显示的 engine_1 备选层以避免重叠；骨骼旋转动画保留。
- 下机兼容针对 BetterModel 3.5.1 验证，缓存通知调用其公开但标注 Internal 的 HitBox 监听入口；前置升级后必须重新验证。目标核心默认拒绝仍在骑乘中的 teleportAsync，应先离座再传送。
- 原模组物理为独立客户端/服务端模拟；此处重新实现服务端油门、升力、悬停、燃耗、碰撞与升级效果，没有声称手感逐帧一致。
- 机炮炮弹用原版箭；投弹用原版 TNT；旗帜使用原版旗帜物品渲染，尺寸/姿态适配；不会包含模组专用渲染管线。
- 货运飞船原配方消耗一架飞船，会吞掉已保存机体的货仓；本包改为箱子、帆、机身、发动机的零件配方，其余配方沿用原模组。
- 地形检查保守扫描机体包络；邻区/未加载区先停止，再异步向所属区取碰撞快照。细小空间无法组装大型机体。没有客户端模组的逐面网格碰撞。
- GUI 素材和模型已通过生成器校验；协议测试不等于真实图形客户端的显示验收。当前版本详情见 TEST_REPORT_1.0.10.md，TEST_REPORT.md 为历史基线。

## 构建

JDK 25，Windows PowerShell：`./build.ps1`。执行 9 项独立 JVM 回归检查，只把自身业务代码与配置打入 target/CloudAircraft-版本.jar。

Maven：`mvn package`；依赖集中在 lib/，作用域 system/provided，不做 shade。源码附完整编译依赖及 SHA-256 清单，运行时公共库由 plugin.yml libraries 下载，不打入成品 Jar。上游来源及许可证见 THIRD_PARTY.md。
