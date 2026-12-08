# 1.0.14 修改后三轮审查

目标 Folia/Luminol 1.21.11，BetterModel 3.5.1，CraftEngine 26.9.2。

1. 功能与范围：新增 AircraftControls 单独适配原版动作输入、菜单和右键武器路由。Shift 下机，疾跑键减油门/下降，交换副手键开原机载界面。保留 W/S/A/D、空格、命令、权限、原 GUI 与翻译 JSON、全部飞行计算。版本 1.0.14。README、安装说明与默认操作提示已同步。
2. Folia 与性能：PlayerInput/Swap/Interact 在玩家事件所属上下文处理。Shift 直接调用已有 manager.dismount；该链检查玩家与飞机所有权，再调用 BM 官方接口。BM 机身交互仍经既有 wrapper 返回玩家拥有者（至少 1 tick），再调用统一右键服务。原生下马事件继续防护 BM 缓存，强制路径维持 nativeDismount。没有新增延迟下机任务、业务层旧调度、反射调度、同步传送、阻塞 IO 或 Future 等待；不增加共享集合。
3. 生命周期与资源：新控制服务无任务、缓存、线程、连接。releaseSeat/quit/death/销毁/停用复用既有三方清理。原监听在 onDisable 注销，既有包装器关闭后屏蔽后续回调。最终方案没有延迟下机旧请求，因此不新增会话令牌或乘客快照状态。

没有规则 5 所列五类监听。协议测试仅验证服务端行为与网络消息，不代表图形客户端渲染测试。具体测试及构建指纹见 TEST_REPORT_1.0.14.md。
