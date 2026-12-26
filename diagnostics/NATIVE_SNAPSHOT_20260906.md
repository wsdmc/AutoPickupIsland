# 原生控件链：框架分支复核与实机合成采集

## 后续更新：权限障碍已解决，日用接线已实现

下文的隐藏 API 放行测试是历史状态。当前以公共 View.dispatchProvideStructure +
自有单节点 NativeNodeWriter 接收数据，框架检查 assist-blocked 后由有界遍历补全子节点；
ColorOsNativeExtractor.Node 与真实 AssistStructure 共用同一筛选器。普通 instrumentation
完整107项通过，不加隐藏 API 豁免、不修改全局策略。

UiAgentNativeProtocol 已接入 PrivilegedAssistHook 和系统工厂 Interceptor。
实机自注册及默认普通 Activity（无自注册）的跨进程读码/品名、错task拒绝均通过。
五个原生商家包为当前官方XML范围，具体Activity/ignoreVis由活动规则决定。
蜜雪真实页面曾触发150ms预算：增加按ClassValue缓存类型反射检查，并让预算不足时
每个Watch仅回退旧Assist；未放大UI线程预算。沿用已有交互后补采信号到原生路线。
最新版实机验收与APK哈希以PROGRESS_20260906.md顶部为准。

## 本次新增 smali 证据

从 ColorOS16 `framework.jar/classes*.dex` 用 baksmali 单独提取，保存到
`native-platform-smali-20260906`，没有仅凭 JADX 推断：

- `AssistStructure$WindowNode`：安全窗口在 ViewExtract 模式直接返回；
  解析 Autofill flags 后加 OEM 标志，再 dispatchProvideAutofillStructure。
- `ViewGroup.dispatchProvideAutofillStructure`：ViewExtract 模式不因
  isLaidOut=false 就剪掉子树；getChildrenForAutofill 保留框架绘制排序。
- `TextView.onProvideStructure`：ViewExtract 跳过多行文字的 viewport
  subSequence 截取；密码仍有专门处理；额外保留文本样式。
- `View.onProvideStructure`：经 mViewExt.appendViewExtractInfo 注入额外字段。

另复核现存 `coloros_trace/oplus_viewextract_service_smali`：
`OplusViewExtractManagerService.requestViewAssistStructure` 写入
`checkActivityIsTop=false`，以 Activity token 调用 requestAutofillData，
flags | 0x10000000。SDK 树请求原本 flags=1，最终 View flags 包含全子控件位。
findCorrectActivity 在指定名称时，从默认 TaskDisplayArea 按组件短字符串
contains(name) 查找，不是无条件取当前前台；名称空时才取焦点任务顶层。

因此“退出时仍能读旧页面”确实有底层能力支持。小米 requestAssistDataForTask
并不自动获得这些 OEM 行为；不能只照抄配置键或把进入延迟改成退出事件。
尚未把 useCurrentActivity/ensureAssistStructureIfNeed 的全部中间消费点追完。

这些发现针对**原生 APP 分支**，不能直接归因于微信小程序 DOM 路径的问题。

## 新代码与范围

`ColorOsNativeSnapshot`：只在源进程按需执行的实验采集器，无生产调用点。
复用 Activity token/子窗口筛选；票据绑定组件、UID、task、token、generation、
nonce、5秒寿命；安全窗口（含子窗口）拒绝。密码和 assist-blocked 子树
在提供者调用前排除。节点/深度/子数/文字和节点间执行预算有上限。

每个节点走平台 onProvideAutofillStructure，补已验证的原版元数据及完整
TextView 文本；按框架 getChildrenForAutofill(INCLUDE_NOT_IMPORTANT_VIEWS)
的顺序有界遍历，保留隐藏及未完成布局的控件。不读取图片/OCR，不用 hint
或 contentDescription 顶替文字。自定义文字导出/虚拟异步树暂拒绝，避免
覆盖应用脱敏或返回后继续被异步修改；并非全部自定义控件都已兼容。

`ColorOsNativeExtractor` 从 app 源目录移动到 shared、原包名不变，供测试
和主模块使用同一份节点筛选器；40,000 字上限保持不变。没有两套测试/生产实现。

没有接入跨进程原生传输、商家 loader、原生通知发布、完成确认或新事件监听。
generation 测试验证的是局部票据拒绝，不冒称真实 Activity 退出事件已对接。

## 最重要的权限边界

普通 OS4 进程的元数据读取 **42项通过**。完整快照构造还需要受限 API，
普通 instrumentation 明确返回缺失 `View.isAssistBlocked`，安全停止。
尝试调用系统 com.miui.whetstone.ReflectionUtils 的 lookup 也被阻止，已移除
这个无效后备，不在代码中留下重复尝试或改名掩盖问题。

完整快照测试使用 Android instrumentation 的 `--no-hidden-api-checks`，
**仅影响本次测试进程**，没有写 hidden_api_policy 或 VMRuntime 全局豁免。
最终系统 hidden_api_policy 仍为 null。访问适配仍未在日用装载器下验收。
Access 构造处定点抑制 BlockedPrivateApi lint：这是已确认的实验能力限制，
并非普通进程可用的证据；不得把 lint 通过当作权限接入成功。

## 实机结果

最终测试包 0.3.2/code6，SHA256
`D17CD0639D55B9371561E5E48D6D70FA5A7E9F7E45E2478E9F564FECE367D10F`。

- 基础普通进程模式42项通过（无隐藏API放行）。
- `Run-NativeMetadataAudit.ps1 -NativeChain`：86项通过；真实合成 View →
  新快照 → 日用同份筛选器 → 未修改原 PCR，得到测试码107、品名生椰拿铁。
- 扩展包含自有 Dialog 双窗口、secure 子窗口拒绝、完整多行文本、
  ignoreVis 两种模式、密码/空文字hint排除、UID/task/token/代际/过期/未来
  时间票据拒绝。没有模拟冒充商家包、没有发通知、没有实际订单或云上传。
- 系统曾拒绝测试包后台启动（日志 Abort background activity starts from
  10329）。现脚本先正常打开测试主界面；外层 toybox timeout 25秒有界，
  超时只 force-stop 测试包，不再依赖 instrumentation 内部 finish 的超时。

主模块本地待安装0.11.2/code24，SHA256
`B152BB66E0BCE7AC1B8BD5CAC5E930F050F58864830477970024EB05BF9F5EBB`，
43,806,299 bytes。构建/lint通过，31项装载边界与APK打包审计通过；
最终同哈希 APK 的11组隔离回归全部通过。
手机日用仍0.11.1/code23；本轮未执行系统/手机重启，未新增商家注入。
当前观察 system_server/SystemUI PID为5861/8265，不能沿用前轮4893/7123。

剩余：正式源进程权限适配、独立原生传输与接收后身份复验、原版退出/返回
时序，以及到小米原生通知点击/确认的端到端。不能把86项当所有商家验收。
