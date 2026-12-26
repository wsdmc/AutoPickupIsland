# LSPosed 20260907 162000 日志审计

对象：用户提供的另一台手机日志，不是本机 ADB 实测。仅解包、读日志、对照源码；未安装、重启或禁用模块。

## 结论

不能据此确认某个模块导致不上岛。可以确认五个作用域齐全、系统装载钩子安装成功；旧启动还执行过工厂重定向。当前启动缺少目标取餐页面的采集—解析—发卡完整证据，不能将“钩子已安装”当成“读取器已成功工作”。

## 设备与版本

- 归档属性：pudding，25113PN0EC，Android 17 / SDK 37，OS4.0.0.26.XPCCNXM。
- 框架 module.prop：LSPosed v2.2.0 (7854)，Zygisk Next 1.5.0。
- full.log:149550 的安装扫描记录：主模块 0.11.7 / 29。此记录不是 APK 内容一致性验证。
- db_scope.txt:507 起：system、com.miui.voiceassist、com.android.systemui、com.xiaomi.aiasst.service、com.xiaomi.aicr，均 user 0。

## 关键证据

相对路径均在 lsp-20260907-162000/。

| 时间 | 证据 | 能证明什么 |
| --- | --- | --- |
| 09:26:18 | log.old_modules_2026-09-07T08_10_20.381499.log:2083，factory redirected to integrated reader | 旧启动系统工厂确实执行过重定向；不是完整读取成功回执 |
| 14:00:33 | log_modules_2026-09-07T14_00_27.70044.log:59，Loader installed | 当前 system_server 钩子安装成功 |
| 14:00:42 | 同文件:215–216 | SystemUI 动画、背景钩子安装成功 |
| 14:02:18–20 | 同文件:255、259、269 | AICR 后备与直接页面观察器、桥接初始化成功 |
| 14:02:23 | 同文件:288 | 小爱官方 MemoryScene 桥接初始化成功 |
| 14:05–14:45 | 同文件:304–341 | 当前只见微信普通聊天、首页、朋友圈活动信号；没有 AppBrandUI 取餐活动、完整识别及发卡链 |

full.log 有 appbrand0/1 服务进程启动，这不等于进入小程序取餐页。旧日志有支付宝 XRiverActivity 监听启动，亦不能证明本次失败发生在微信。

## 异常和冲突边界

- full.log:37181、40496：AI 通话被 umms_selfcheck 杀进程；40654：小爱主进程也被杀；60838：AI 通话被 umms_pressure 杀进程。前两次 AI 通话随后重新初始化并接收信号。杀进程有客观证据，但未知失败页面时刻，也未确定策略来源，不能直接归因 NoActive 或断言这是不上岛根因。
- HyperCeiler 有 SharedUserPatch / QuickScreenshot 安装报错，且开机未解锁前读取凭据加密 SharedPreferences 导致其自身进程崩溃。未见据此导致本模块钩子失效的证据。
- 有 HyperIsland、HyperCeiler、btm.m.os4.systemuihook 等相关 UI 修改；后者记录修改展开岛玻璃效果。属于可能重叠的功能，不是已确认冲突。
- 框架 verbose 在 16:17 和 16:19 出现 IPackageManager Binder buffer full。不是磁盘空间不足，也没有与取餐采集失败建立时序因果。
- tombstone 头信息涉及输入法、KernelSU、QQ 等历史进程；未据此发现本模块相关的系统界面连续崩溃证据。只做进程/时间筛查，非每份 native 栈完整审计。

## 诊断文案问题

PrivilegedAssistHook.java:120 的旧文案 `system_server hook is not used` 只描述该 AI 通话采集入口，已不能准确概括三合一架构。SystemCollectorLoader 独立安装在 system_server，不应据此误判系统装载缺失。此次未改代码。

## 截图补充与其他模块复核

用户后续截图 20260907-163429-bfbe45.jpg 显示系统装载记录是 PID 4863 / 12:55:27，其他入口已是本次启动。与日志 PID 4222 / 14:00:33 相比，确认 UI 的装载信息仍属旧启动，不能用其中“模块已更新或不可用”诊断当前安装。

源码存在诊断可靠性缺口：SystemCollectorLoader.bindHealth 用 healthBound 一次性门控；HookHealth.flush 吞掉 IPC 错误且不检查 accepted 回执，只在状态 revision 改变时补发；没有 USER_UNLOCKED 补报。MainActivity 刷新按钮读取 Provider 缓存，不主动探测系统钩子。BridgeProvider 明确 directBootAware=false。日志中用户直到 14:02:17 才解锁（full.log:13146–13151），晚于系统启动阶段。因此“未解锁时首次上报失败且之后没有新状态”是源码支持、与时序相符的解释，但归档没有该次 IPC 失败日志，不能声称已实锤具体失败点。诊断链与读取器主链独立。

| 模块/类别 | 当前归档证据 | 判断边界 |
| --- | --- | --- |
| NoActive + LibNoActive | system 中初始化广播冷启动、服务启动、冻结相关钩子；存在解冻其他 APP 日志 | 后台调度排查对象；未找到直接拦截本模块或 AI 宿主记录，不能把 UMMS 杀进程自动归因它 |
| HyperLight | 当前 SystemUI 已安装 NotificationBehaviour、GlassUnify、BlurRadius、BlendColor、TextColor、HeadsUpTextColor 等 | 与通知外观和行为明显重叠；不证明它影响系统工厂 |
| HyperIsland | 当前 SystemUI 安装原生岛模糊，以及 DynamicIslandWindowViewCreator 的 handleDynamicIsland 钩子 | 若已经发通知但不上岛，适合单项对照；无证据说明它阻止页面读取 |
| HyperCeiler | 当前系统框架 SharedUserPatch、QuickScreenshot 报错；自身在解锁前崩溃 | 这些异常属于它自己的功能，未见本模块因此初始化失败 |
| btm.m.os4.systemuihook | 大量记录仅存在旧启动，最后见 11:39:40；当前 modules 日志和模块 DB 不见它 | 不应列为已确认正在运行的冲突模块；不能仅凭 root 的 systemui_mount 名称确定二者关系 |
| HyperBackground | 模块 DB 有记录，scope 导出未见其作用域，modules 日志未见执行记录 | 仅安装记录不足以判断正在影响后台 |
| customiuizer | DB 有多个作用域，当前 modules 日志没有具体功能执行记录 | 不能由包名断言它启用了哪些功能 |
| 双歌词、车联、主题等 | 有安装/部分加载记录 | 未找到通向取餐链路失败的直接证据，暂不优先干预 |

16:19:42 有本模块到 KernelSU 的 AppsFilter BLOCKED；目标不是微信、读取器或 AI 桥接，不是取餐链路被拦截的证据。

## 下一步所需证据

在报错的那台手机上，保持模块配置不变，进入一个确实可见取餐码的目标页面并记录时间，紧接着截本模块“系统装载 / 内置读取器”的展开诊断详情，导出同期日志。需要页面类型（微信小程序 / 支付宝 / 商家原生 APP）及商家，不需要付款或下新订单。

先判定是工厂未重定向、读取器无回执、页面未匹配、解析/去重拦截还是发卡失败；只有发卡已成功而界面不显示时，才优先对 UI 修改逐项做可恢复 A/B 验证。不要仅因模块名单重叠批量卸载。
