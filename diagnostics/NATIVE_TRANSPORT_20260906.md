# OS4 原生读取器跨进程日用接入

## 实现范围

- `ColorOsNativeSnapshot` 的公共 `ViewStructure` 单节点接收器，原型普通权限107项通过。
- `UiAgentNativeProtocol` 经小米 ContentCatcher/UIAgent 服务路由；只读 SharedMemory 复用现有 DOM 信封。
- source UID/Activity/task/nonce/寿命与当前源生命周期双端校验，40k文本/6000节点/150ms采集预算。
- `PrivilegedAssistHook` 当前 XML 精确匹配后调用新读取器，复用同一 PCR/事件/通知路径。
- 5个现有原生商家包进入系统工厂范围；具体26个Activity/ignoreVis由官方规则决定。
- 无新增常驻OCR或轮询；原生界面沿用已有交互后350/1200ms合并补采。

## 实机发现与修复

注意：下面“入口覆盖/再次注册”是早期定位。20:38进一步读到DataHub重复token直接拒绝，0.11.3快速返回5次有4次落错入口；0.11.4改为自身token注销后注册。精确smali与支付首返验证边界见DOM_PAYMENT_RETURN_20260906.md，不能把早期少量返回成功当注册竞争已消失。

1. 真实蜜雪页面比合成页大：首次实现连续WORK_LIMIT。将重复的继承链/方法扫描改为ClassValue类型缓存，不延长150ms预算；WORK_LIMIT每Watch回退旧Assist一次。优化后主页837节点、完成详情229节点成功。
2. `onResume`后入口被原组件覆盖：`stock-contentcatcher-native-smali/y/h.smali` 的 `e()` 注册 `y/h$f`；`com/miui/contentcatcher/Interceptor.smali` 的 `notifyActivityResume()` 调用它。`y/h$f.onUIAgentEvent` 直接调用AICollectorController.buildXMLRequest，把请求字段回显到XML结果，导致 version=1/code=0却无mio.reader/mio.status。
3. 修复不Hook上述混淆类：集成 `Interceptor` 在原 `notifyActivityResume` 返回后，调用官方 `registerUIAgentListener` 恢复本包UID的委托入口；只接收system/root调用，普通请求仍转交原Interceptor，Binder仅弱引用Activity所属wrapper。无跨包注册/无后台恢复定时器。
4. 1747构建重启后系统工厂传输、切APP再返回均通过，但停留128秒后点击换码失败。进一步找到OS4 `InterceptorProxy.dispatchTouchEvent` 在 `mContentExtensionEnabled=false` 时直接早退；不能依赖可选三指/内容扩展开关。新增公共 `Window.Callback` 委托，仅在已授权规则读取安装页面信号后启用，pause/destroy撤回；不消费输入、不更改设置、不存事件坐标。原宿主异常及返回值保持，模块异常吞掉，不能覆盖宿主后装回调。独立真实Window保护12项与原107项合计119项通过。新EA0B构建长停留日用验证待做。

## 验收区分

- 自注册合成传输、系统工厂装载的无自注册合成Activity，均已成功读码/品名并拒绝错误task。
- 优化版日用TeaPickupActivity的0523经新采集/PCR/超级小爱原通知上岛，商品名草莓摇摇奶昔（冰），截图 `mio-native-tap-20260906.png`。
- 独立蜜雪APP3.3.59：完成详情返回308字符及取餐码标签，原PCR完成状态抑制新卡；这不是待取餐订单正例。
- EA0B重启后生命周期入口已验证；20:04页面停留约5分半后0524自动上岛、商品名完整。默认关闭的内容扩展开关未改；无重进。普通stock安全窗口拒绝和原DOM跨进程探针均通过。
- 岛正文精确返回Tea；重复0524抑制、确认合成0524消卡、同码不复活、新0525正常上岛。未确认真实订单。截图见PROGRESS顶部。
- 本轮没有真实下单、付款、确认真实取餐、清除用户记录或上传页面。
- 未安装的其余4个原生商家仅有规则/解析回归，不记为真实APP端到端通过。

最终APK哈希和安装验收见 `PROGRESS_20260906.md` 顶部；本文保留发现过程，不以合成通过代替真实覆盖。
