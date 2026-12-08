<p align="center">
  <img src=".github/assets/cloudxmc.png" width="112" alt="CloudXmc">
</p>

<h1 align="center">CloudAircraft</h1>

<p align="center"><strong>沉浸式飞行器玩法的服务端实现与历史版本源码。</strong></p>

<p align="center">
  <img src=".github/assets/cloudxmc-project.svg" alt="服务端插件">
  <img src=".github/assets/cloudxmc-status.svg" alt="源码迁移">
</p>

<p align="center">
  <a href="https://github.com/CloudXmc">组织首页</a> ·
  <a href="docs/organization/MIGRATION.md">来源与整理记录</a> ·
  <a href="docs/organization/CONTRIBUTING.zh-CN.md">参与贡献</a>
</p>

---

目标是把 Immersive Aircraft 按原版源码移植为纯服务端插件。1.0.15 按用户要求调整冲突键：再次右键当前座位下机，Shift/Ctrl 减油门/下降，F 打开机载界面，并统一骑乘右键开火。1.0.13 修复离线丢物、事务伤害丢失、武器槽位、高空快照和涉水引擎五项审查问题，详见《更新说明-1.0.13.md》。**当前仍未完成 1:1 还原**；其余可实现待办及客户端限制见《原版还原对照表-1.0.12.md》。

开发者 xWtree，组织 https://github.com/CloudXmc 。原模型、贴图、图标、GUI 图集、原 zh_cn/en_us 与源码改编来源为 Luke100000/Conczin 及贡献者的 Immersive Aircraft，GPL-3.0-only。来源与文件指纹见 THIRD_PARTY.md、ORIGINAL_BASELINE.json。

## 环境与安装

Java 25、Folia/Luminol 1.21.11、BetterModel 3.5.1、CraftEngine 26.9.2。前置插件单独安装，lib/ 只用于编译，不放进服务器 plugins/。运行时公共库由 plugin.yml libraries 下载，业务 Jar 不捆绑 API。

正常停服并备份后更新 Jar，确保仅有一个 CloudAircraft Jar。保留全部配置、aircraft/ 与新增的 item-returns/（失败物品返还数据，不是缓存）。从 1.0.12 升级无需更新资源素材或重新生成资源包；首次安装沿用 1.0.12 完整资源包与配置。原版客户端无需 Fabric/Forge。

Folia 官方调度、PlayerInputEvent 和 teleportAsync 依赖 Paper 下游 API，不承诺纯 Spigot。folia-supported 只允许加载，不是线程安全证明，版本升级后须重验。

## 原版操控

| 机型 | 操作 |
| --- | --- |
| 双翼机、竹制浮筒飞机 | 空格加油门，Shift 或疾跑键（默认 Ctrl）减油门/刹车，W 压机头，S 拉机头，A/D 转向；默认不随视角转向 |
| 飞艇、货运飞船、战斗飞艇 | 发动机自动启动；W/S 前后，空格上升、Shift 或疾跑键（默认 Ctrl）下降，A/D 转向 |
| 四旋翼 | 发动机自动启动；W/S 前后，空格上升、Shift 或疾跑键（默认 Ctrl）下降，A/D 横移，随头部朝向 |
| 旋翼机 | W 蹬踏蓄力至阈值；空格上升、Shift 或疾跑键（默认 Ctrl）下降，A/D 转向，食物等级须 >5，并消耗饥饿 |

再次右键当前座位下机；F（交换副手键）打开机载界面。原版 R、B、E 专用模组输入无法直接上行至纯服务端，对应入口为现有 /aircraft leave、/aircraft boost、/aircraft manage。原版可选鼠标飞行、自由视角和独立摄像机尚未复刻，本版经用户授权将冲突操作适配到原版动作键，见 更新说明-1.0.15.md。

原版参数与 11 种升级 JSON 保存在 Jar 的 original/，升级的负属性先逐份相乘、正属性再累加。钢锅炉是引擎速度/燃耗升级，不是油箱。历史重复升级保持可取回，新 GUI 安装遵守原版去重。

燃料槽存实物，各锅炉独立保存燃烧 tick，<=1000 补料，<=900 低油；煤 1600、煤块 16000 tick，原版额外烈焰粉 1200。燃料表由目标 1.21.11 核心导出 280 项，证据见 VANILLA_FUEL_BASELINE_1.21.11.json。创造模式默认不需要燃料利用率，但已有实物储备仍按原版补料。自创常驻仪表条已撤销，仅用原版燃料/蹬踏提示。

## 菜单与数据

GUI 保留原图集、分组及翻译，支持左右键、半组、逐个、Shift 与货仓拖放；取消存取必须落地的自创限制。不同物品直接交换、机载数字键交换、双击收集尚未支持；大货仓仍分页，不能把原生容器当成模组客户端 Screen 的完整复刻。异步存取提交期间短暂 busy。

每架飞机身份、所有权、锁定/信任、辅助机库、原铁锭维修、残骸领取、旧武器实现仍为兼容旧数据而保留；这些不是原版机制，后续必须继续还原。碰撞已按原尺寸主实体与方块形状逐轴裁剪，载体移动/水面高度仍有差异，数值公式通过并不代表完整移动管线一致。

配置新增 original.yml，完整中文注释。旧 config.yml 的 speed/acceleration/turn/climb/burn/fuel、fuel-values、flight.ceiling 不再驱动原版积分，保持旧读取 API。其他名称、模型、座位/货仓、权限、数量限制保留。语言 language: zh_cn/en_us，原 JSON 字节不改。

存档新增可缺省 boilerFuel，旧总燃料只迁移至首个锅炉，不复制。回退旧版必须恢复升级前 aircraft/ 备份，不能把新格式直接交给旧版。

## 指令与权限

主指令 /aircraft（别名 /plane、/ca），含补全。menu/list、catalog/help、manage、leave、seat、boost、engine、cargo、fuel、upgrade、banner、pack、repair、lock、trust/untrust、recover、fire、give、reload 保持兼容。乘坐时 UUID 可省略；give/reload 需管理员。

cloudaircraft.use 默认所有人，cloudaircraft.combat、cloudaircraft.admin 默认 OP。PlaceholderAPI 提供 %cloudaircraft_owned%、%cloudaircraft_riding%；Vault 预留联动。AircraftAPI 只返回不可变存档/数值飞行快照，不暴露活实体。

## 验证与构建

JDK 25 下运行 ./build.ps1，执行 47 项 JVM 回归，只打包自身类/资源。Maven 可执行 mvn package，API 统一在 lib/，不做 shade。独立上游抽取方法差分共 7000 组，协议运行测试、真实目标版本、摘要与限制见 TEST_REPORT_1.0.12.md。没有图形客户端验收，不声称模型零闪烁或手感逐帧完全相同。

1.0.15 修复地形碰撞把滑行速度清零造成无法起飞、空槽显示全部武器配件。新增 config.yml 的 rate-limits：指令 300ms、完整操作 200ms、聊天提示 300ms、弹幕 1000ms、重复提示 1500ms；可配置 0–60000ms，0 关闭对应项。持续飞行输入不设冷却，/aircraft leave 不限速。已有配置只合并缺少的键，不覆盖自定义值。

1.0.16 修复载体右键上机被重复冷却拦截；本次仅替换 Jar，无需更改配置或资源。重启重叠残影在隔离重启测试中尚未复现，不能据此认定已修复。


## 1.0.17 独立档案与闲置清理

每架飞机使用 `plugins/CloudAircraft/aircraft/<UUID>.json` 独立文件，包含机型、所有者、位置、创建/最后使用/删除时间及删除原因。普通玩家可查询自己的档案，`cloudaircraft.admin` 管理员及控制台可查询全部并删除，均有 Tab 补全：

- `/aircraft records [页码]`：分页列出档案，聊天列表 UUID 可点击复制。
- `/aircraft info <UUID>`：查看单架详情，时间为 ISO 8601 UTC。
- `/aircraft delete <UUID>`：管理员清除机体、燃料、货物和升级，不掉落/退款；保留标记为 DELETED 的审计档案。重复删除不会重复处理，迟到保存和重启不能恢复它。

`config.yml` 的 `idle-cleanup` 默认 enabled=true、days=7、check-seconds=300、batch-size=50。超过 7 个自然日无人使用的 ACTIVE 飞机每 5 分钟分批清除，离线时间计入；有效交互与乘坐会刷新最后使用时间，风吹、惯性和自然下落不刷新。正在乘坐或处理物品事务的机体不会被自动清除。背包中 ITEM、DESTROYED 和已删除档案不参与自动清理。

旧档案首次升级从迁移时开始完整 7 天宽限，并立即原子保存，重启不会重置计时。已有配置只合并缺失的 idle-cleanup 项与 archive-/idle-cleaned 消息，保留自定义值；未合并时读取内置缺省值。无需更新模型、原版 GUI、语言素材或资源包。回退必须恢复升级前 Jar 和 aircraft/ 数据备份。
