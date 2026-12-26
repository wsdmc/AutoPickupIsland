# ColorOS 官方读取器直接执行实验

本实验不按某一版微信重新编写读取方法，而是装载从 ColorOS16 固件得到的**未修改 oplus-framework.jar**，调用其中原 `WebViewExtractHelper` 与 `android.util.Reflect`。当前整份 JAR 保留为隔离依赖载体（11,665,487 字节），尚未裁剪依赖闭包；不是声称提取后的单个读取器就有 11 MB。不会写入系统 framework 或更换 boot classpath。

## 原实现与适配边界

- 原 DEX：正向/逆向 View 遍历、原可见性判断、WebView/配置类名识别、type 0～5 脚本生成、执行方法查找、父类与非公有方法遍历。标准 WebView 直接执行；自定义 View 的回调另有下述安全适配，不能把全部适配代码称作官方原字节。
- 配置层：按 m6.e.I / m6.p / m6.h 原方法对照的 webviewname / miniVersionCode 策略，已通过已安装测试包版本 → 合成 XML → IPC → 原读取器选择自定义容器验证。合成 XML 并不等同实际远端 RUS 更新；真实同步流水线尚未连接新载体。
- OS4 外层：Activity token 归属窗口快照、请求身份/IPC、超时/取消/旧页拒绝、结果大小和树大小限制。
- 未调用：原 process 的 OEM 服务入口、report 全局批次状态、导航 type 6。没有伪造 callerPackage 绕过原服务白名单；OS4 跨进程调用由既有 UIAgent 系统鉴权负责。已接到系统自动装载载体，但目标仍硬限测试包，未扩到微信。

ColorOsWebViewClient 保留原有默认转写后端；只有显式传入 OriginalColorOsWebReader 的实验实例才调用原 DEX。原 ReflectException 通过空字符串回调时，外层将其当作失败，拒绝发布空结果。

实测原动态代理将 toString/hashCode/equals 也当作数据回调，第一轮在这个人工边界失败。因此自定义 View 现在通过轻量 CallbackGuardView 接收原 DEX 生成的脚本；真正目标方法仍由原 Reflect.on / methodWithParamCount 查找、原 Reflect.invoke 调用。外层只校验签名/拒绝歧义，传入能正常处理 Object 方法并捕获回调异常的代理，避免把原不安全代理直接交给目标 View。这是明确的宿主安全差异，未修改原 JAR。并非按微信版本或方法混淆名写死实现，也没有在微信进程启用。

## 复现

testapp 和 collector-carrier 的 Gradle copyOriginalColorOsReader 打包原资产；源可用 `-PcolorOsFrameworkJar=绝对路径` 指定，但必须匹配已审计 SHA。编译和运行时均校验 SHA256：

`3B47A02BEC547B3218F8A9FF94E11BB443E985B9B980314A9E0BEDD82DF8AF78`

本地执行 `diagnostics/Verify-OriginalReader.ps1 -Module testapp`（或 `collector-carrier`）会核对打包资产与原 JAR 逐字节哈希、长度，并检查编译适配器的原方法入口；它明确不是实机测试。

重连后，只安装测试 APK，冷启动：

```powershell
C:\adb-fastboot\adb.exe -s 3B1F4UE5MS13HQRR shell am force-stop io.github.mio.autopickupfixture
C:\adb-fastboot\adb.exe -s 3B1F4UE5MS13HQRR shell am start -W -n io.github.mio.autopickupfixture/.DomAuditActivity --ez run_audit true --ez original_reader true
```

须核对实际前台和本次 run_id，不把旧 preferences 的 PASS 当作新结果。新增步骤包括原 DEX 的真实可见性/遍历、父类私有读取方法+混淆回调接口、OS4 Activity token 窗口→原 DEX→真实 DOM。既有真 DOM/原 PCR/批次/超时测试也使用该实例；显式模拟可见性的原选择器转写测试仍是独立对照，不混称原 DEX 遍历。

## 当前状态

2026-09-05 重连后只更新测试 APK：原读取器+安全外层模式 **68 项 PASS**，run `94c18461-ce21-43d7-a7db-ffbc68bb9ad0`；默认转写模式 **63 项 PASS**，run `c50412c8-7202-474a-b94e-fb404e07016f`。第一次不带保护的原代理模式通过58项后在 Object 方法人工测试失败，未崩溃系统，不能抹去这项差异。

最新测试包 SHA256 `19945D1AC99AE89158726E330FDEE6C3735D6807AE4B63A351EA23D3697CF715`。六组隔离套件也重新全通过（26/42/55/73/15734/5544）；主模块没有安装开发版本，载体没有更新，系统装载实验保持关闭，system_server/SystemUI PID 前后均5912/8259。没有重启、微信采集或微信/QQ作用域变更。测试结束已停止测试进程。

以上是前一轮记录。最新系统载体组合实验见下节；真实小程序、原生命周期/实际云规则更新/通知端到端仍未完成，不能据此给出全链路百分比或多版本全面兼容保证。

## 系统自动装载 + 原 DEX + XML 选择（2026-09-05）

载体 v2/0.2-original-fixture-only 已实机验证：普通 `NativeFactoryDomActivity` 没有主动载体加载/UIAgent 注册/Hook，原系统工厂自动装载载体后，第一次有效请求才在短生命周期线程中校验、加载原 JAR。一次进程仅尝试加载一次，普通小爱请求继续委托 stock，错误请求不触发原代码加载。整个载体请求（含首次加载）最多5秒，切页/销毁后的返回拒绝使用。

`Run-NativeOriginalCarrier.ps1` 是显式真机实验（不是纯测试）：需已安装匹配载体/fixture、推送隔离诊断，并有当前启动已装载的独立 fixture Hook；脚本不启用持久模块、不重启。临时 enable 文件始终在 finally 中移走；另核对冷启动后 maps 只含原 ContentCatcher。若当前启动没有 Hook，则安全失败回退，不自动扩权。

本轮全部通过：stock 的 FLAG_SECURE 原拒绝；过期、导航type6、错Activity、错误选项类型、类数/方法长度超限拒绝；真实 DOM 与 nonce；原 JAR 的 maps 和返回后端标记；自定义容器无匹配类规则时不支持、匹配当前已安装版本时成功（真实隐藏 WebView DOM、混淆回调名、Object 方法保护）。在第一个有效读取前，maps 确认 stock/无效请求没有加载原 JAR。这证明的是代码按需加载，不是整机零功耗测量或完整小爱手动功能验收。

采用 i6.l.g/i/j 的 smali 分支分别构造选择参数：type4 才用版本类名；支付宝type4正向多View；其他type4逆向last-only；appexit/activityexit/原测试包的可见性标记，和type1/type3只对appexit放宽的区别保留。该分支层是转写，不冒称原 g/i/j 整个服务方法已执行；其中标签变更/同意引导等后续条件尚未全部移植。

实际安装载体 SHA256 `313B7A93BDBD79CCEECA11086649B7BD11824BAD05C767C5A3D8896057A518F5`（7,396,734字节）；fixture `14051255CA14D4089CE08A262BA045D8996E5767981026D0640982324568C5CE`。开发主模块 `9F09577FF0C117A790EC116245A013265D725CF124474121FAEB5500AA07763E` **未安装**，只在隔离诊断进程作为代码输入。六组纯套件26/42/55/73/16935/5544全通过；16935中新增1201项是smali分支断言，raw对照仍11623项。

重测原读取器模式68 PASS，run `40bea090-231d-4fcb-b17e-a35071f93008`。本轮没重启，system_server/SystemUI仍5912/8259；生产模块仍code15/v0.9.3，安装时间11:53:25，原四项作用域不变。实验入口关闭，独立模块停用，未在微信/QQ启用。

同一最终构建的默认转写模式63 PASS，run `a943de82-2197-4e9c-b261-dc5394d98efc`。核对本次前台与状态后停止测试进程，再确认enable标记不存在、系统PID未变。
