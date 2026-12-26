# 支付首返 DOM 延迟：证据与回归

## 真实观测（0.11.2）

- 用户蜜雪小程序刚支付后首次慢；清状态后重新进入快。最后有效事件标记 ColorOS-local，不是云识别。
- 20:15:29.954 支付返回后重建 AppBrandUI00 watch；20:15:35.393 TIMEOUT；20:15:37.039 才转发305字符。20:16:16.184重新进入→20:16:16.616转发。
- 旧日志不能区分元数据(type3)、正文(type4)、读取器装载和传输，不能断言支付延迟只有一个原因；也没有真实支付前后 DOM 就绪时间。

## 0.11.3

- requestTracked返回取消票据；源Activity pause或请求到期清掉旧ticket；job.done先置位，迟到回调不能再发送或占住新请求。
- 加入不含页面内容的type/stage/queue/source计时及元数据/正文阶段结果。主APK SHA95987B0088ED08E03AC731E6318F93BF29580AA7049272E0DBCAC8A36664E8D2。
- 13隔离套件、43装载边界、构建/lint通过；普通权限原生/窗口/取消合计127断言通过（此前部分启动发生foreground/idle超时，不能算通过，后来重装fixture后完成）。
- 20:34:33安装code25并重启boot192。系统工厂无自注册测试页延迟首个JS回调4秒，读取期间切Home，得到STALE/type4/stagePAUSE，耗时468ms（source449ms）；5秒后没有第二次Binder回执。
- 但紧接着resume的请求落到旧XML入口NO_STATUS，等待后仍未恢复；再次切换才成功。随后5次快速Home/返回，4次失败、1次成功。取消测试通过不等于整个返回链通过。

## 注册竞争：修正此前“覆盖”说法

- 原固件 `../contentcatcher_trace/miui_framework_smali/miui/security/DataHub.smali:1190` 的registerUIAgentListener：contains(token)时直接返回，不替换！
- `InterceptorProxy.notifyActivityResume` 将生命周期发到worker后，主线程继续注册framework客户端；worker的原ContentCatcher.notifyActivityResume又调用y/h.e注册XML客户端。谁先成功取决于线程顺序。
- 之前wrapper只再次register，无法保证替换已存在的XML客户端。这不是猜测WebView没加载能解释的全部。
- 0.11.4先解析两个公开API，在原resume delegate结束后主线程对自身package~UID注销并注册wrapper；只接收system/root，普通请求仍委托stock，非小程序微信Activity不接管，无新轮询/定时重试/混淆成员Hook。保留原有Activity与请求权限、generation和寿命检查。
- 真支付首返是否还存在JS未就绪或商家数据异步延迟，仍需下一笔真实订单时使用分阶段计时核对，不能以合成测试宣称全修复。

## 0.11.4 安装后

- SHA E64DE5059770D101043187EC3280FE7A6A6573F82DE11F5AF18EC9A9111D297D；20:40:57安装，boot193/PID5618及8274稳定。
- Run-DomReturnAudit：冷启动104ms；连续10次返回全部原版DOM成功，总耗时15–57ms；普通stock安全窗口拒绝保留。这里计时是探针开始到回执，非真实支付/上岛时延。
- 延迟首次JS4秒的NativeFactoryDomActivity：离页332ms内STALE/stagePAUSE；立刻resume后新请求25ms完成，等待5秒旧回调无第二次Binder回执。与0.11.3失败相比，测试触发方法相同。
- NativeTransport系统工厂无自注册通道通过；127原生/窗口/取消断言通过。127测试先被系统Abort background activity starts from10329拦截（两次），用instrumentation启动后1200ms显式am start本测试页成功；Run-NativeMetadataAudit增加可选ShellForeground复现此无权限更改的启动方式。
