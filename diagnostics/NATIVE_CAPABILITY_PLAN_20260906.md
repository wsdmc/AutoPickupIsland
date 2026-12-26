# 原生采集缺口：系统字段、触发和端到端的实现方案

本轮仅考察/隔离测试，不安装主模块或测试 APK，不重启，不购买订单，不新增商家进程装载。
手机仍0.11.1；0.11.2为待安装构建。本文件不宣称以下方案已经实现。

## 一、信息生产端不能靠读快照后猜测补齐

原 ViewExtImpl.isVisibleToUserIgnoreRoot 检查 attachInfo、windowVisibility、逐祖先 alpha/transitionAlpha/visibility、DecorView特例、getGlobalVisibleRect。
OplusViewExtractManager.appendViewExtractInfo 在真实View旁写入 extraClassName、getBoundsOnScreen、getVisibleBoundsOnScreen、isVisibleToUserIgnoreRoot等字段。
普通小米 AssistStructure没有足够信息重建以上所有条件；18节点合成实测全部缺字段，但这不等于18节点文字不可用。

### 可以优先采用的 OS4 对应能力

- 现有系统 ContentCatcher Interceptor.onUiAgent 本来就在源Activity进程，能够得到真实DecorView；z.j.j为原生View遍历。
- InterceptorHideFunctionHelper.getViewBoundsOnScreen(View,Rect) 包装 View.getBoundsOnScreen(rect,true)，支持实际变换；不要用简单left/top相加冒充。
- 源View可直接读实际类名、父链、alpha、globalVisibleRect；transitionAlpha等隐藏方法须先验证OS4反射访问，异常时返回能力缺失，不能默认可见。
- 小米原z.j.j先剪掉不可见子树，z.l.c还把TextView空文本换hint、类名换accessibilityClassName。因此现有XML输出**不能无损转回ColorOS节点树**，光换解析器不够。

### 建议实现顺序

1. 仅在合成fixture中实现 metadata producer，对真实附着View采样；不先扩散到商家APP。
2. 复用已验证的Activity token窗口筛选，按请求返回本Activity/子窗口的信息；禁止其他窗口、FLAG_SECURE、密码、assist-blocked。
3. 新原生协议独立于DOM type0–5，携带来源UID/userId、task/token、generation、nonce、deadline和明确capability。源View变动/退出时丢弃旧结果，不把新页面配给旧订单。
4. 验证后才考虑让三合一系统工厂按云规则的原生包/Activity装载读取组件。当前loader仅微信/同签名fixture，尚未扩大。即使不勾商家LSP作用域，也会在商家进程运行组件；不能称“完全无注入/零风险”。不在system_server内同步查provider/扫描View。

当前云XML控件树26个Activity项中18项ignoreVis=true，这些项的节点选择不依赖可见性布尔值；不是“18/26 APP验收通过”。其他8项需要真实可见性能力才能进一步贴近原版。extraClassName/矩形并不都直接作为PCR输入，优先补影响选择和页面身份的字段。

## 二、官方事件逻辑的新证据

源文件均在coloros_trace/ExSystem_full_smali或ExSystem_full_smali3：

- h6.o注册Oplus任务变化、TaskStackListener及按配置的AppSwitchObserver；任务数据含task/user/label/场景，不能只保留包名。
- h6.v转发appenter/activityexit/appexit等；h6.c0通过按键ACTION_UP及Shell BackInvokedProvider覆盖返回，按m6.e.R所判断的目标范围注册/退出。
- **i6.g.j明确拒绝appenter、activityenter或ignoreExtract=true。** 进入事件参与上下文/生命周期，并不等于此入口立即采集。OriginalNativeTriggerAudit实际执行未修改DEX，8项早退断言通过；不初始化原系统服务，也不声称其他事件已实机接通。
- 当前云useAccessibility=false、use_observer=false；存在viewfocused/viewclicked处理代码不是默认启用证据。不得为了凑事件把全局无障碍/帮看轮询打开。
- i6.g.a同任务viewfocused距上次采集<500ms直接跳过；appexit距上次<1500ms且上次为activityexit时走完成队列分支，避免重复采集。
- i6.g.q队列中未完成且非处理态的项等待检查；年龄>400ms可丢弃，appexit仍往后交接。400ms是队列分支，不是“每400ms轮询屏幕”。
- i6.b.f采集超时5000ms；ViewExtractProxy带feature=1和activityName。还需继续追服务端退出窗口选择，不能假定小米当前前台就是ColorOS所需的退出页。

### OS4 对接原则

进入时更新目标/按需挂接监听；将返回、Activity退出、APP退出与对应的旧任务/窗口身份绑定。
先在测试进程记录不含文本的事件轨迹，比较Oplus状态机，再替换现有限次重采样。
不为了“照搬进入不采集”立即删掉日用版现有自动触发；替代通道验收前会退化。
源事件缺失时保留明确标记的有界后备，不声称等同原版。

## 三、无需下单的端到端验收设计

现有DOM/PCR合成测试、原节点差分、实际系统Assist取树分别有效，但尚不能合并说完整商家端到端通过。

新增场景以实际云XML目录驱动，必须区分5个控件树APP与喜茶GO网页分支：

- 正常出码；同页延迟出码；多窗口弹层；返回/切APP的末次页面；旧结果迟到。
- 真隐藏/透明祖先/屏幕外裁剪；ignoreVis开关差异；图片码不伪装文字；密码/安全窗口拒绝。
- 未展开、展开、666幸运码与广告666区分；优惠券/门店号干扰；完成状态与确认记录独立。
- 同码去重、换码、确认取消、再次进入、隔日相同码；原生通知实际存在、点击回到合成页、其他通知不受影响。

每一例按“页面事件 -> 系统采集 -> 原规则/PCR -> 状态与去重 -> 小米原生通知 -> 点击/确认回执”逐段留结果。
测试入口不得直接塞取餐码、冒充商家身份或绕过完成状态。模型展示测试与识别测试继续分开。
这些全部通过后，真实商家只需用户正常消费时抽验；不要求专门买咖啡。
