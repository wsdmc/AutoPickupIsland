# ColorOS 取餐码全链路审计 — 2026-09-05（未完成移植，禁止当发布验收）

## 当前交付边界

本轮只修复、构建并独立验证解析适配层，**没有安装新模块、重启手机、修改 system_server 或微信/QQ**。
`app-debug.apk` 仍为开发构建，版本号暂未递增，不能视为已经修好线下所有问题的版本。
“约 30%”仅为当时工程粗估，不是按源文件数量或测试用例计算的验收比例。

用户要求：原版解析器、去重、显示策略、配置更新及跨系统缺失能力均尽量完整移植；保留手动入口，不干扰其他通知。
下列缺口未关闭前不得宣称“100%”“完美复刻”或建议依靠该版本正常取餐。

## 1. 已复现并修复到源码的缺陷

### 1.1 原版插件缺少宿主依赖

独立 Android `app_process` 加载现有模块 + 原版 PCR APK，在
`OrderInfoProcessor.initData()` 复现 `NoClassDefFoundError: com/google/gson/Gson`。
插件本身未携带 Gson；模块原来的依赖列表也未提供 Gson。
`ColorOsRecognizer.recognize()` 原先吞掉全部异常后走自写 `safe-regex-fallback`，因此无结果和运行故障无法区分。

现已显式依赖缓存中的 Gson 2.10.1，不修改原版解析类。
这是对独立运行环境的确证；未对事故发生时的活跃 AICR ClassLoader 注入新诊断，不能仅靠此声称所有截图都由该单一故障导致。

### 1.2 不再覆盖原版判定

- 删除自写取码正则、取邻近数字兜底、去掉标点后当作码的 normalizeCode。
- 原版成功结果保留第一个原始候选，不再将日期拼接成数字码。
- 保存完整结果 Bundle，以及 orderTime / orderStatus / processType / orderPageFlag / drinkTemperature。
- 不再对 PCR 输入全局去重。原版依赖相邻列表元素，重复的标签/状态必须保留。
- 对原版单例有可变静态字段的整次调用加串行保护。
- 失败关闭，诊断报告失败类型，不输出页面文本/可能含个人内容的异常消息。

后续修改也已移除上游 AssistStructureExtractor 的全局去重，并剪除隐藏/透明/密码/assist-blocked 父节点的整个子树；任务标签、URL、hint 等不再混入 PCR 订单正文。构建检查已通过，但尚未用真实瑞幸树验证，不能据此宣称等价于 ColorOS JS 页面提取。
**结果字段目前被保留，不代表订单状态策略已接入发布；实际 route 仍存在配置路径代填问题，尚未修复。**

### 1.3 显示层猜商品名造成二次污染

原 `IslandPublisher.displayProduct` 在原版商品名为空时，截掉以“商品”等词开头的一行。
“商品直减”“商品兑换券”因此会变成“直减”“兑换券”。已删除该猜测，仅无商品名时显示品牌订单占位。
模型选择不再扫整屏 event.content，防止首页推荐改变当前订单模型；完整原版模型选择配置尚未接入。

## 2. 独立对照验证

`diagnostics/ColorOsPcrAudit.java`：隔离进程，原版 OrderInfoProcessor 与当前适配器逐字段比较。
不发通知、不联网、不修改运行中模块，不打印采样页面原文。

- 肯德基详情、列表合成样本：原版均输出 A0270；本地原版商品名为空。
- 瑞幸合成详情：原版输出 004 / 生椰拿铁。
- 瑞幸仅优惠券样本：原版无取餐码。
- 模块最后保留的真实历史订单：原版输出 completed，orderPageFlag=true。
- 共 33 项断言通过：码、商品名、状态、时间、页面标志与原版一致；保留重复边界；禁止广告推断商品和模型。
- `:app:assembleDebug :app:lintDebug --offline` 成功，lint 0 errors / 21 warnings。

这些测试**不是**小程序 JS 抓取、真实页面隔离、云端识别或订单生命周期的验收。
截图没有原始 DOM，不能用手写样本代替现场数据并宣布准确率问题全部解决。

原版 PCR APK SHA-256：
`6ABA211CC9499C70B986DCBCEF8669999211AF1A8B49E828C4A7299E9E9CF0B4`

## 3. 原版识别不是常驻 OCR

证据位于 `../coloros_trace/`：

- `jadx_ch_c.java`：MiniProgramPagePathExtractor 请求 specific_type=0 / resultType=3。
- `oplus_framework_jadx/sources/android/view/viewextract/WebViewExtractHelper.java`：
  - resultType 3：JS 获取 href / __route__ / __appId__ / HybridData appId。
  - resultType 4：按实际 route 和 targetRoutes（或 useLabelPathChange）选择 body.innerText，返回实际路径、appId、query；支持 wx-root-portal-content。
  - resultType 5：结构化节点、文本、坐标、尺寸，附小程序元数据。
  - 有可见性、WebView 类名、extract_last_only 等条件，不能用所有窗口展平替代。
- `AIUnitHandler.java` (g6.f)：B/F 构造有顺序的内容列表；n 构造 appName / 实际 appPath。
- `PCRCodeManager.java`：原版 processLocal 先规则，无码才跑 ORT，再 checkModelResult；processCloud 是另一分支。
- `OrderInfoProcessor.java` + `PCR_smali/.../OrderInfoProcessor.smali`：日期排除、邻近词、品牌特例、餐品关键词/词典、状态、时间、订单页判定。

当前缺陷：PrivilegedAssistHook 用 preferredRecognitionTarget 把配置中的期望路径写成实际路径；只靠 label 推小程序身份。
AssistStructureExtractor 把多页面、首页推荐、历史订单等合到一个集合；节点自身可见不等于祖先/所在页面可见。
最新现场保存文本确有这些内容混合，页面层隔离是重点，不能只调正则。

小米原生候选通道：`../contentcatcher_trace/miui_framework_jadx/.../InterceptorProxy.java` 和
`../contentcatcher_trace/jadx/sources/com/miui/contentcatcher/Interceptor.java` 确有系统内置跨进程采集及 WebView JS 执行。
但现有 UIAgent 接口已看的 catch_way 是节点采集/查找等，尚未证明能无目标进程修改地提交 ColorOS 任意 JS。
“系统权限”本身不能直接得到另一个进程的 WebView Java 对象；不能将加 system_server scope 描述成已解决该问题。

## 4. 去重与显示策略（已定位，未移植完成）

原 `ScanCodeFluidCloudManager.java` (o6.r)：

- a1：持续维护当前卡片映射，同身份已有卡时比较代码和来源；新码会处理旧卡，不是无限增加通知。
- e1：序列顺序及 BREENO/CLOUD 等来源优先级，防晚到旧结果覆盖新结果。
- u0：同码、同应用名的跨应用品牌重复抑制。
- H0/s0：关闭历史中同码检查；状态4比较关闭日期，状态3比较完成日期，还区分新结果状态与来源；按本地日历日期，而非固定24小时。
- n6.a 身份包含标识及 userId；移植不能忽略工作资料/多用户。
- a0：已完成结果结束匹配卡片，并考虑来源。

原 `AIUnitHandler.java` (g6.f)：

- p/l：原始状态映射，再按 order_status_finish_time_gap 判断订单时间。
- **该固件默认240分钟，并可能覆盖 completed 判断；不能自作主张把任何 completed 都一律丢弃冒充原版。**
- G：无订单时间时根据具体品牌、真实页面路径、prepare-status 列表修正状态1或8。
- v：黑路径、路径命中、label-path-change 与 orderPageFlag 联合过滤。
- need_waiting_status、未知码占位、云图兜底都是独立分支。
- 显示寿命还受 seeding_min/middle/max_time、max_time_unfinish/finish 等配置及用户操作影响。

小米 `../live_20260904/voice_memory_smali/classes2/com/xiaomi/voiceassistant/memory/island/d.smali`：
`m()` = ((currentTimeMillis & 0x7ffffff) << 4) | (AtomicInteger++ & 0xf)，每次新 ID。
原版 Xiaomi notify 不会按我们的品牌/码做合并。
`MemorySceneActionReceiver` 的 ACTION_MEMORY_SCENE_BUTTON / notification_id 调原生 cancel，手动确认行为须保留。

当前 AicrHook 仍是“进程内最近一个 sourcePackage|appId|code + 10分钟 + 同日”抑制。
这不能替代原版当前卡片表、关闭记录、序列/优先级和多用户处理，**尚未修复重复卡片全链路**。

## 5. 云配置分三类，不能混称

### 5.1 小程序白名单（现有按钮同步的内容）

`https://iwisdom.apps.coloros.com/wisdom/getRuleManage`，AIFluidWxAppletList。
名字、id、origId、disabled；不是识别 XML，不含已观察到的动画资源下载。

### 5.2 识别/显示 XML（本轮确认有独立 RUS 更新）

`AIFluidCloudRusHelper.java` / 原 m6.e 和 m6.e$a smali：

1. 内置 `/system_ext/etc/sys_aifluid_config_list.xml`。
2. 更新文件 `/data/oplus/os/config/sys_aifluid_config_list.xml`。
3. Provider `content://com.oplus.romupdate.provider.db/update_list`，查询 `version, xml`，条件 `filtername="sys_aifluid_config_list"`。
4. ROM_UPDATE_CONFIG_LIST 通知包含对应 filter 时调用 e0，解析/拒绝降级、AtomicFile 保存、重新加载和通知管理器更新。

网络配置的原始证据：
`E:/MIO/ColorOS16/my_stock/etc/extension/com.oplus.app-features.xml`：
`com.oplus.romupdate.url = https://rus-service-cn.allawntech.com/post/`
RomUpdate utils.g.t 拼接 `Query_Update`。

`RomUpdateService.java` ReqList 含 infos(code/md5)、OTA/OS/Android/产品/语言/运营商等字段；
utils.f.b 使用 z.d 加密，再包 JsonRequest(version=4)，还涉及请求头、响应解密、版本与文件校验/增量更新。
**不是 GET 一份公开 XML；本轮尚未请求到服务器最新 XML，不能显示“规则已更新”。**
当前小米系统未找到 com.oplus.romupdate 包及上述两份系统路径文件，不能直接依靠 ColorOS Provider。

### 5.3 PCR 插件/模型/图像素材

解析插件含本地 ORT 模型和商品词典。云算法还有 CloudRequest、KMS/签名、AIUnit FramePackage 等依赖。
XML 中明确注释：云侧算法通常用来显示餐品名，本地一般不用；useCloud 不是“是否启用本地ONNX”的同义词。
当前 Rule.Target.modelFallback 错把 useCloud 用在本地模型许可上，尚待按原分支重接。
动画资源在系统素材包，不应把白名单同步当动画更新；独立资源/插件升级通道仍需追。

## 6. 完成验收前的工作顺序

1. 原版页面提取协议与小米系统通道能力验证，保留实际路径/身份/节点边界；先测试包，再用户指定小程序。
2. 完整加载并使用原版全局策略/每品牌策略，不再只挑路由和配色。
3. 原版订单状态、当前卡片表、关闭记录、来源优先级迁移；桥接官方确认，不触碰其他通知。
4. 独立 XML RUS 同步的可信校验、版本回退与原子更新；UI 分别显示白名单/XML/插件版本。
5. 云文本识别、按开关允许的图像兜底、模型资源升级。不得在审计中擅自上传现场订单/截图。
6. 全场景回归：跨页/隐藏历史、同品牌新码、返回页面、广告变更、同码隔天、确认/超时/重启、双品牌、来源竞争、多用户、云规则更新生效。

生成的完整 ExSystemService smali 已分三份保留：
`../coloros_trace/ExSystem_full_smali`、`ExSystem_full_smali2`、`ExSystem_full_smali3`；
不可仅看 classes.dex 就称完成多DEX审计。JADX 文件仅辅助阅读，关键分支必须回 smali 核对。

## 7. 瑞幸未出码与 666 幸运码补充

原 OrderInfoProcessor.getOrderCodeList：Luckin 无候选且存在完整“取餐码”标签，保留 waiting 状态。
原 g6.f.C / AIUnitHandler.java：need_waiting_status 为 true 且无码、原状态 waiting 时，生成状态 1 和 `$t('strings.card_pickup_code_unknown')`。
原 o6.r / ScanCodeFluidCloudManager.java：

- 约 932 行：观察任务不把未知码占位加入 pickupCodeLists。
- 约 1288 行：关闭未知码卡片不记录号码关闭历史。
- 约 2258 行：已有匹配卡片时，未知码结果不结束/替换已有卡片。

源码现在解析 need_waiting_status，并跨 Rule → PickupEvent JSON → Result.waitingForCode 保留策略。
等待出码仍不是 found()，不把中文占位伪造成真实码。AICR 单独报告等待状态，**尚未发布未知码卡片**；必须先接齐替换和关闭记录，避免再次出现重复卡片。

新增原版 APK 对照样例（非现场 DOM）：未展开返回空码 / waiting / 生椰拿铁；666 单独一行、幸运标签相邻、同一行三种形式均返回 666 / 生椰拿铁；“赢取666幸运取餐码”的活动样例返回空码。没有添加幸运码专用正则或重复数字黑名单。

最新隔离测试通过 73 项断言（本轮未重读手机缓存历史订单），含内置原 XML 的微信/原生瑞幸 waiting 开关、跨进程保留及真实码优先的语义检查。assembleDebug / lintDebug 均成功；这不包含未知码通知发布或完整去重验收。

现场采样边界：uiautomator 仅得到 438 字节空 FrameLayout，不能作瑞幸内容验收。随后一次性 Assist 探针未取得有效输出，复查前台已离开瑞幸；未继续采集其他页面，没有点击、发通知或安装模块。探针源码为 diagnostics/LuckinAssistProbe.java，仅允许前台任务标签含瑞幸/luckin 的微信 AppBrand，并在回调重新检查，8 秒超时。

手机安装版仍 versionCode 15；新构建仅放在 /data/local/tmp 做隔离测试，未替换运行中模块。

## 8. 生命周期基础分支与小米投递回执（后续开发，未部署）

### 原版身份及优先级证据

- ExSystem_full_smali/i6/g.smali 调 f6.i.E：isWebView + k6.c.m(实际 label, host) 时用实际 label 拼 host 包名，否则用 m6.k.r()；为空再回退 host。
- m6.k.r 是字段 a；m6.e 解析 scan.package_name 时通过 T 写入，不是 app_package 或 origin_id。
- ExSystem_full_smali3/n6/a.smali：equals 只比上述标识和 userId，hashCode 为 Objects.hash(标识, userId)，时间与替换 flag 不参与。
- g6.g$a 原序号为 DEFAULT=0 / LOCAL=1 / CLOUD=2 / BREENO=3 / OBSERVER=4。
- o6.r.H0 的人工关闭豁免取决于 f6.i.w()=="BreenoMemory"，不是仅看算法来源 BREENO。超时状态 3 对新状态 1 放行；人工关闭状态 4 按当天抑制。
- o6.r.e1 对不同码比较 sequence，BREENO 可越过旧序号；相同码时，已有 BREENO/OBSERVER 不被 DEFAULT/LOCAL/CLOUD 覆盖。

新增 ColorOsLifecycleRules.java 保存这些纯判断及未知码分支，明确保留源位置。**尚未挂接完整当前卡片表、关闭记录持久化、observer 副作用，不能当作完整去重已生效。**

### 小米原生桥接改动

原 live_20260904/voice_memory_smali/classes2/com/xiaomi/voiceassistant/memory/island/d.smali 与 d$h.smali：

1. notify 参数四是 Function2<Integer, Boolean, PendingIntent>，生成通知 ID 后调用两次；null 返回沿用原来传 null 回调时的两份 null PI。
2. 参数五 Function0 在真正 NotificationManager.notify **之前**调用，不能当发布完成回调。
3. 最终使用 Android 框架 notify(int, Notification) 重载。

VoiceAssistNativeIsland 现在通过参数四拿本次通知 ID，按 ID（再校验 title + memory payload）关联装饰，不再用 PENDING[code] 全局匹配。没有重写确认按钮 PI 或挂钩微信/QQ。

原先广播即时 OK 只代表 coroutine 已安排。现使用 goAsync、4.5 秒 elapsedRealtime 截止和框架 notify 的 after hook；只有该调用无异常返回才报告 POSTED。该状态含义是**提交通知调用成功，不是保证通知已呈现在岛上**，AICR 提示已相应改成“已提交超级小爱原生取餐通知”。

超时/投递不明用 UNKNOWN 区分确定未调用的 REJECTED；UNKNOWN 不立即发兼容卡，不写成功去重。过期的本次 ID 若迟到则在 notify 前阻断。异常回调有保护；通知钩子不可用则不调用原生管理器。未决调用/迟到 ID 的保留上限 128，达到上限不再安排新的原生发布；仅事件触发的一次超时任务，没有新增常驻轮询。此限制是跨系统防护，不宣称 ColorOS 原版策略。

**旧卡取消、未知→真实替换、官方确认记录仍未接通；此轮没有取消手机上任何卡片。** ID 关联、goAsync 和迟到处理还需要测试包的真实 Hook 路径验收；隔离进程测试不等价于 Hook 验收。

### 本轮验证

- assembleDebug / lintDebug 成功。
- LifecycleRegression：桌面 34 项，Android 隔离运行 38 项（包含直接加载未改 ExSystemService APK 的 n6.a，验证时间/flag 不影响 identity、多用户隔离及 hash 精确一致）。两者是重叠测试，不累加。
- ColorOsPcrAudit 再跑 73 项通过；无通知、联网或现场页面采集。
- 未安装开发 APK、未重启/杀进程，手机仍为安装版 code 15。

## 9. 当前卡片表迁移及边界回放（未接入在线通知）

新增 `ColorOsCardLedger.java`，保存当前卡片、关闭记录和每码首次发送时间，按 o6.r 的 a1/e1/q1/I/H0/V/A0/E0 分支实现纯状态表。输入必须先经过原版页面、订单状态、开关和 distinct 策略，不是从任意文本直接建卡。

- 同码更新原实例、未知→真码替换、已有真码不被未知覆盖、来源与 sequence 优先级。
- 同 app_name/同码的跨宿主重复抑制；待替换旧卡遇到另一宿主的同品牌同码时，只结束本次对应旧实例。
- q1 的餐品更新条件：LOCAL 不补餐品；CLOUD 补空餐品；BREENO 可替换餐品。不能自行把每次抓到的文本改成更“聪明”的覆盖策略。
- 确认按通知实例 ID 关联，旧按钮不能清掉新码；未知码关闭不入真实码关闭历史。
- 原版人工关闭按本地自然日判断，不是无限期 brand+code 去重；无需插入其他订单，隔天同码也可再次显示。
- 清理按原始 4 小时 reference 门槛且当地时间至少 04:00 执行；原 LocalDateTime.withHour/Minute/Second 保留毫秒，reference 更新为当日零点值加固定 86400000。未添加常驻清理计时器。

关键构造器差异经 smali 核实：`ExSystem_full_smali3/g6/g.smali` e/f 两个关闭时间默认 **Long.MAX_VALUE**，不是 0；c() 返回 f（超时），d() 返回 e（人工关闭），m() 返回 g（识别时间）。E0 即使对超时记录也检查 d()，错误的 0 默认值会提前删除当天超时记录。已修正并加入反例。

原 g6.g.equals 比较 d 字段（号码），但没有覆写 hashCode；不应假定原 HashSet 天然按号码去重。当前纯表用记录列表保留 I 的“更新旧项后仍可能加入新对象”语义。

跨系统有意差异：原 Seedling 先结束旧卡再发送新卡；当前桥接状态表采用 plan/commit，收到宿主成功回执后才提交替换，未确认前保留旧卡。容量上限也是安全适配，不冒称原版行为。尚未接通知取消、官方确认回调、持久化或 Gleaner 观察任务；不要把这些回放计为线上去重已完成。

`CardLedgerRegression` 本轮桌面 **55 项通过**，覆盖等待→666、确认旧实例、新码、隔天同码、并发旧结果、双宿主、LOCAL/CLOUD/BREENO 餐品覆盖以及跨天清理。首次新增测试在 04:00:00 边界失败，原因是原 reference 保留此前的 2ms；已按原分支拆成边界前/边界后两项，不改原清理条件来迎合测试。

`LifecycleRegression` 增加直接反射原 g6.g 默认关闭时间和 equals/hashCode 的 4 项对照，**本輪新增的 Android 项尚未运行**。之前 Android 38 项的结果保持历史含义，不可把新测试计入已通过总数。

## 10. Gleaner 订单观察链路与独立 H5 云规则

### 10.1 不是首次识别的同一个解析器

目前确认的链路是：

```text
ExSystem 原版页面识别 → o6.r 当前卡片表
  → bind com.oplus.gleanerservice / oplus.observeagent.intent.action.OBSERVE_TASKS
  → Messenger: pickupCode / taskId / actualUrl / appId / label / savedCodes / detailPage ...
  → th.f 协调任务 / th.h 生命周期及小程序变化事件
  → th.d: 实际路由选择对应 H5 规则
      ├─ lh.a → kh.a → ViewExtractSDK → Oplus framework → 应用进程内 WebView JS
      │    → mh.a HTML 查询 → th.e 条件/映射 → th.g 订单状态 schema
      └─ 无有效 H5 schema → 截图 → 有网时远端解析（8s 超时）
  → th.d 校验 savedCodes、重复失败计数、状态单调性
  → Messenger updateInfo → ExSystem r1 → OBSERVER 来源更新当前卡片
```

观察任务的原资产 `Gleaner/assets/observe-config.json`：version=2026032301，pickupCode interval_millis=60000、execution_duration=1800000，**enabled=false、enable_v_1=false**。这只证明出厂默认值和存在可配置分支，不证明用户的 ColorOS 实机正在启用哪组云配置。

th.h.h0 的页面事件在距上次触发 **>10000ms** 且任务运行中才重新触发（等于 10000 仍跳过）；默认观察参数为 60s/30min。不能把这说成当前模块的短窗口 Assist 轮询就是原版事件链路，也不能承诺移植全部观察能力后绝对零功耗。

### 10.2 瑞幸、订单身份和终态防抖

原始证据：`Gleaner_smali/classes2/th/d.smali` onDispatch，约 1400–1818 行；状态枚举为 `th/d$b.smali`。

- schema 为空，或 status 与 waitTime 都为空时累计失败；达到 5 次清零。
- 一般任务此时置结束原因 3；**详情页且 AppID=wx21c7506e98a2fe75 的瑞幸例外，不按这条结束，继续保留观察机会**。这个 wxid 在原 applet-wechat-observe-config.json 映射为瑞幸咖啡。
- 返回非空号码且原任务 savedCodes 非空时，号码必须属于 savedCodes，否则不更新旧订单。原版“观察已有订单”不是“看到任意新码就改掉旧卡”。新订单仍须首次识别链路建卡/重启任务。
- 已完成/已取消连续计数，达到 3 次置结束原因 1；其他状态清零终态计数。
- 状态序号为 已下单→制作中→待取餐→已完成→已取消，已知状态倒退不派发；未知枚举值可派发但不修改 lastStatus。
- 666 在已检查的 observer 分支没有专用数字黑名单；原 PCR 的幸运码判断见第 7 节，不用猜测广告中的任意 666 是订单码。

### 10.3 H5 提取不是把所有文字打平

源：`Gleaner_smali/classes2/th/e.smali`、`mh/a*.smali`、`lh/a*.smali`、`kh/a*.smali`。

- lh.a 带 specific_type=0/resultType，使用 ParcelFileDescriptor 与 ViewExtractSDK.requestSpecificViewExtract 返回 HTML 包装结果。
- mh.a$a 解析 JSONArray 包装：多项取最后一项；嵌套数组取第 2 项（只有 1 项时取第 1 项）；支持字符串形式的内层数组。不是把多层页面内容全部拼接。
- mh.a 按 itemNodeQuery 和 listNodeQuery 分出基准节点；各订单内分别查询 code/status/waitTime。找不到任何基准节点时会回退整份 document。
- findType 0/1/2 对应 class/id/CSS selector；resultType 覆盖全部文本列表、首/末匹配、前/后邻接文本、ownText、属性值。
- th.e.f 按规则顺序选第一个通过条件的候选；method 包括 notnull/default/text_start_with/contains/equals，link_to 可是常量映射或 pattern= 正则提取。
- **HTML parser 不执行 CSS 布局，也没有通用“隐藏历史一律过滤”保证**。隔离当前订单依赖正确的采集目标和下发选择器；th.e.g 最终只使用结果列表的第一条。不能认为只把原 HTML parser 搬入、喂入任意完整页面就自动正确。
- 此 H5 路径构造 th.g 时餐品名等字段为空，主要补号码/制作状态/等待时间；它本身不是缺失商品名的万能修复。餐品字段仍要接首次 PCR/模型/云算法及原 q1 合并条件。

新增 `diagnostics/OriginalH5Audit.java`：直接加载 **未改 Gleaner APK**，构造合成 HTML 验证节点边界、前导零、属性、ownText、包装层与条件映射；不调用应用/服务初始化，不读取屏幕、不导航、不联网、不发通知。已 javac/D8 编译；**ADB 当前设备列表为空，未执行 Android 测试，暂无通过计数**。原 APK 41,511,843 字节，只作为外部诊断输入，没有整体塞入模块 APK。

反编译陷阱：JADX 对单 DEX 的 mh.a 显示别名 `ap.a`；实际 classes3 的 ap.a 是 HTML 库属性对象，完全不是 collector。调用点以 smali `Lmh/a;` 为准。`PickupCodeHtmlCollector.java` 是早期查错类得到的辅助输出，不是本链路证据；正确辅助文件为 `PickupCodeHtmlQueryCollector_mh_a.java`。另外 th.e.g、th.f 和 ObserveConfigManager 的 coroutine Java 输出有重复/错误空值分支，不能直接复制 Java 输出编译后声称原版一致。

### 10.4 H5 云规则网络与缓存

原 `ObserveConfigManager.C("pickupCodeH5Query", actualAppletAppId, continuation)` 经 B/A/m 到网络查询，参数为：

| 请求字段 | H5 查询值 |
| --- | --- |
| packageName | com.tencent.mm |
| activityName | 真实小程序 AppID（不是猜测的页面 route） |
| configVersion | 1 |
| bizName | pickupCodeH5Query |
| updateTime | 默认空字符串 |

`fi/f.smali` POST `https://iwisdom.apps.coloros.com/pageRuleResolve/getActivityRule`。HTTP 包内业务 code=200 且 data.pageRule 可解析才作为新配置；pageRule 是序列化的 PickupCodeOderQuery 列表，包含 appId/url/listNodeQuery/itemNodeQuery/codeQuery/statusQuery/waitTimeQuery。

Room ObserveAgentNetConfigEntity 按 scene/package/activity/version 缓存，原有效期 **216000000ms（60 小时）**；网络失败保留旧 DB。导航配置是另外的 scene `pickupCodeObserveConfig`，有 `pickup-code-observe-config.json` 资产兜底（CoCo、KUDDO、KONOMI、Manner、MStand 等 detail/pay-success→list 映射）。资产中的 com.oplus.test/pullWXMiniProgram 是系统跳转 schema，不是拿来 HTTP 下载的网页。

EncryptInterceptor 的请求信封为 encryptKey + encryptData：AES-256/CTR/NoPadding，密文与 IV 用 `%IV1%` 分隔；AES key 用 Tink hybrid/ECIES 包装，context=`tink_ecies`，公钥从 manifest `rule_config_public_key` metadata 读取。日志里写 RSA 不代表实际使用 RSA。响应 data 用同一 AES key 解密后再解析；不能只 POST 明文 JSON 并把 HTTP 200 当同步成功。

**本轮没有向此端点发送请求，没有获得在线 H5 配置，更没有取得在线 RUS XML。** 当前手动按钮取得 AIFluidWxAppletList，不能因此显示 XML/H5/动画已更新。这几条通道应分别显示版本、来源、校验结果和“已加载”的时间。

### 10.5 跨系统的关键缺口与验收表

| 环节 | 原版证据/可复用部分 | 当前模块缺口 |
| --- | --- | --- |
| 页面变化信号 | ExSystem 事件与 Gleaner 小程序事件/任务调度 | 小米信号是适配实现，尚非原版链路 |
| 实际页面与身份 | framework JS 的 __route__/__appId__/href，taskLabel+userId | PrivilegedAssistHook 约 470 行仍用 preferredRecognitionTarget 填 route，非实际采集值 |
| 可见页内容/HTML/节点 | WebViewExtractHelper、lh.a、mh.a$a | AssistStructure 不等于原 DOM 协议，现场树保真未验收 |
| 原 PCR | 未改插件 APK、原本地/模型解析 | 原解析单元已对照；页面输入和云分支未齐 |
| 商品名/温度/模型 | 原 PCR/cloud schema + q1 + XML style | useCloud 被用于本地 modelFallback 的历史混用仍需纠正；不能靠全页广告猜餐品 |
| 初始状态和等待出码 | g6.f 及 need_waiting_status 原分支 | waiting 已保留，未知码卡片尚未在线发布 |
| 去重/确认/替换 | o6.r + 新纯 ledger | 55 项本地回放；原生通知实际回调/取消/持久化未接完 |
| 持续观察 | Gleaner th.f/h/d/e、H5/截图/远端 | 已定位；未移植其后台导航、刷新、帧率限制和执行环境 |
| 云配置 | 白名单、RUS XML、H5、观察基础/导航配置 | 只有白名单现有同步；不能混称完整策略同步 |
| 渲染/点击 | 已提取模型/动画与小米原生通知桥 | 不等价 ColorOS Seedling 渲染器完整移植；原回页与订单身份绑定待实机验收 |

**系统权限不等于应用进程内执行能力。** ColorOS 无外加微信 LSP Hook，是因其 framework 内置 WebViewExtractHelper，在目标应用进程中调用 WebView.evaluateJavascript（自定义 WebView 走反射）。只在 Xiaomi system_server 提高权限不会自动新增缺失的客户端 Binder/DOM 执行实现。要继续满足“不 Hook 微信/QQ”，需先核验 OS4 已有系统提取通道能否保留实际 route/HTML；若不能，必须明确说明哪项能力无法等价，不能用猜路由冒充复原。

当前结论：原版代码覆盖面进一步扩大，但端到端迁移仍不完整，维持此前约 **35% 的粗估**，不因多反编译几个类或增加纯测试提高“实际搬运完成率”。这不是精确度量，更不是 35% 品牌可用率。

### 本轮验证及现场边界

- assembleDebug / lintDebug 成功（纯 ledger 修正后）；诊断类 javac/D8 成功。
- 桌面 ledger 55 项通过；原 H5 真机对照、新增 g6.g 对照尚未运行。
- ADB devices 此时列表为空；没有新的现场采集、推送、安装、重启、取消通知或网络订单上传。此前已安装 code 15 的状态未由本轮重新读取，不把离线状态写成已再次核验。

## 11. 设备重连后的隔离验证（2026-09-05，未安装）

重连后确认 OS4.0.0.31.XBLCNXM / SDK 37，root 可用。将开发 APK 和未修改的 Gleaner / ExSystem / PCR 原包放入 `/data/local/tmp`，仅使用独立 app_process 运行诊断，没有安装这些 APK，也未启动 Gleaner 服务。

原包电脑/设备 SHA256 完全一致：

- Gleaner：42D7FD5AD09EC4CEAF2E8EFD9378FF5CBFE6CEDACF4F93F37955AE57BAE8FC0D。
- ExSystem：7EC5BC4F1BB6E3A06694B4593622263641E3F5A01C486D1301CB49F0E22D34A9。
- PCR：6ABA211CC9499C70B986DCBCEF8669999211AF1A8B49E828C4A7299E9E9CF0B4。
- 本次开发 APK：3404D50390F4C08A1B4634D49416B5189B7092012F028822C973F55098C78484。

### 测试结果

| 隔离测试 | Android 真机结果 | 覆盖边界 |
| --- | --- | --- |
| OriginalH5Audit | 26 项通过 | 原 mh.a / th.e，合成 HTML，不是现场 DOM |
| LifecycleRegression | 42 项通过 | 含未改 n6.a 身份、g6.g 关闭时间与 equals/hashCode 对照 |
| CardLedgerRegression | 55 项通过 | 当前开发 APK 中的状态表；不是实际通知取消/确认 |
| ColorOsPcrAudit | 73 项通过 | 未改原 PCR 与适配结果逐字段对照，含瑞幸 waiting / 004 / 666 / 广告样例 |

测试覆盖有交叉，不累加成“196 个场景”或移植进度。

### 诊断包污染问题已查明并纠正

初次 CardLedgerRegression 命令显示 Killed / exit 137；crash buffer 证明实际是独立诊断进程的 AssertionError：当天超时记录清理断言失败，不是据此认定系统 UI 崩溃或内存不足。

排查发现原 `diagnostics/classes` 还留有 14:24 编译的 ColorOsCardLedger 及内部类；旧打包命令把它们和测试一起打入 audit DEX，且 CLASSPATH 将该 DEX 放在开发 APK 前面。因而加载到了关闭时间仍为 0 的旧类。把开发 APK 放前面即通过 55 项；随后以全新目录重打**仅含诊断类**的 DEX，再恢复原 CLASSPATH 顺序，也通过 55 项。不是改断言来放过失败。

新增 `Build-IsolatedAudit.ps1`：每次创建全新生成目录，javac -implicit:none，并逐个检查 jar 的类名白名单，禁止混入业务类。`Run-IsolatedAudit.ps1 -Serial <设备序列号>` 顺序执行四套测试，逐个检查 ADB 退出码、PASS 汇总和传输哈希，避免前面失败被最后一条命令的 exit 0 掩盖。

上述完整脚本已在重连设备上实际执行，26 / 42 / 55 / 73 四组汇总全部符合预期，脚本 exit 0。

当次复查 system_server / SystemUI PID 与测试前一致；安装模块仍 code 15。无现场内容采集、页面跳转、通知增删、模块安装或重启。**解析/状态表隔离验证已通过；仍未完成自动采集→原规则→原解析→实际通知替换/确认/回跳的在线验收。**

### 云接口审计补充，尚未联网验证

继续核对 `Gleaner_smali/classes2/fi/b.smali` 发现请求还串接签名拦截器：除 EncryptInterceptor 信封外，需要 sign/appId/timestamp/requestId 请求头，签名输入包含加密请求体、HTTP 方法、固定 API 路径与时间戳。之前第 10 节仅描述加密信封，不是完整可用 HTTP 客户端；不得省略签名后把 HTTP 返回当已取得规则。

此处只记录协议与代码位置，不抄出嵌入的签名材料，也未发送配置或订单网络请求。

## 12. 原路径/RUS/订单状态决策层落地（2026-09-05，开发包，未安装）

本节更新第 10.5 节中“猜 route”和“useCloud 混用”的代码状态，不改写前面各轮的历史测试结果。完整跨系统链路仍未验收，维持约 35% 的粗估，不把断言数量折算为场景可用率。

### 12.1 已修改的运行源码

- `Rule.pathTarget/activityTarget` 按原 m6.k.a/b 改为精确匹配，删除子路径/Activity 后缀匹配；空白名单不再等于放行所有页面。
- `Rule.isBlacklisted` 按 m6.k.z / k6.c.i：null、空字符串、字面量 `null` 拒绝；唯一非空条目为 `black_all` 时只允许对应白名单；与其他条目并列的 `black_all` 不具备该特殊含义。普通黑名单精确比较，不扩展为目录前缀。
- `Target.useCloud`、事件 useCloud 和本地 ONNX 分离。XML useCloud 是 m6.k.w / k6.c.s 的远端算法资格，不是本地 ONNX 开关，也不是用户对图像上传的授权。旧事件 modelFallback 不升级为远端权限。
- `ColorOsRecognizer` 按 g6.f.n 分别给 WebView 传实际 route、原生页传实际 Activity；本地模型输入改为原 `String.join(", ", lines)`，不额外加入方括号。本轮隔离 PCR 测试仍只执行本地解析，没有执行 ONNX 初始化/推理，不宣称模型运行已验证。
- `PrivilegedAssistHook` 删除 preferredRecognitionTarget 代填实际 route。AssistStructure 未提供 __route__ 时保留缺失信息；不把规则 filter_paths 或 launch_path 假充页面事实。新增 ruleAppName/ruleOriginId/actualTaskLabel/webView/pathObserved/fuzzyMatch 跨进程字段；实际路径不去除前缀、问号或空格来强行命中白名单。
- 缺实际小程序路径时 recognizer 在载入插件之前返回 `ActualMiniProgramPathUnavailable`，模块诊断说明原因；RouteCache 不让缺路径事件覆盖已知导航。老协议事件没有 pathObserved，不能把历史猜值当已验证路径。
- 新 `ColorOsRecognitionPolicy` 保存原 XML 的时间阈值、路径/模糊开关、远端文本/图片/观察开关、黑名单 label 和三类 order_prepare_status。附加测试 XML 不覆盖生产 XML 根策略。
- AICR 自动链路按当前 RuleRepository 重新取匹配规则及策略，不沿用旧事件中的等待/云开关；已接真实码页面 gate 和新候选状态 gate。没有改官方手动通知发布链，也未扩大 LSPosed 作用域。

**发布限制：此开发包当前会拒绝没有实际 route 的微信自动识别事件。** 这是删除猜测后的能力缺口暴露，不是“微信识别已经修好”。为避免让用户正在使用的自动功能退化，本轮没有安装开发包；待 OS4 实际页面采集能力接通并验收后再替换运行版。更不能恢复填假路径以使测试/通知看起来通过。

### 12.2 已核实的订单状态分支及尚未实现的副作用

权威源为 `ExSystem_full_smali/g6/f.smali` 的 C/G/l/p/v/x，`m6/k.smali`、`m6/m.smali`、`m6/h.smali`，以及 `n6/e.smali` 的 a；Java 反编译只辅助阅读。

- g6.f.p：completed→2、uncompleted→1、其他→0；但 order_status_finish_time_gap > 0 时改用时间结果，**覆盖包括 completed 在内的文本状态**。原构造器缺省 240 分钟，内置 XML 也是 240；配置 <= 0 才不覆盖。
- g6.f.l：空时间/解析失败返回 1；`SimpleDateFormat("yyyy-MM-dd'T'HH:mm")` 沿用默认宽松解析和当地时区，允许可解析前缀后带额外字符；毫秒差转分钟向零截断，年龄 >= gap 为 2，否则 1。没有自创严格日期校验。
- 只有原 orderTime 为空才调用 G：按宿主（native/微信/支付宝）、app_name 和精确 detail_activity/path 找首个匹配配置；输入 list 必须包含完整状态元素，不能用全页子串、模糊品牌或状态拼接。匹配则 1，未找到该页的准备状态则 8；无对应配置保留原状态。
- g6.f.C 的 waiting + need_waiting_status 最后覆盖为状态 1，原未知码语义仍单独保留，未用假数字或把“商家未提供”当真取餐码。
- g6.f.v：启用 use_label_path_change 的小程序先查黑名单；非 fuzzy 且白名单路径直接允许；否则只有 send_card_when_fuzzy_match && orderPageFlag 才允许。内置 XML 未配置 send_card_when_fuzzy_match，原默认 false，不能擅自打开。
- n6.e.a 非 debug 分支：状态 2 不进入新候选缓存，另外请求 o6.r.a0 结束对应订单；状态 8 不把新结果写入缓存。当前自动桥已阻止 2/8 新发卡，**尚未实现 a0 的既有卡精确关闭、副作用和前台候选缓存整体调度**。不会用取消所有取餐通知代替，也不会取消官方手动卡。
- 原版离开页面/手动事件才派发缓存、观察、候选合并/序号等策略仍须连接。当前立即发布的宿主适配不是该完整调度器。

### 12.3 原 APK 对照与编译结果

新增 `RecognitionPolicyAudit`，最后一次 Android 运行：**11751 个断言通过，其中 7997 次直接原包方法对照；60 组规则输入 = 47 条内置规则 + 13 组专门的边界规则**。这些是组合断言，不是 11751 个真实订单/页面，也不是支持 60 个品牌。

直接执行未改 ExSystem APK 的：

- m6.k.a/b/w/z（原活动、路径白名单、远端资格、黑名单）；原 m6.n/l 构造器。
- m6.e.B/F/H/W（黑名单、filter_paths、monitor_activities、prepare status XML 读取器），逐条对照整份内置 XML 的解析结果。
- m6.m.c 的状态串分割，m6.h 原默认开关，g6.f.l/x 的日期和近期时间判断。

XML 读取器在独立 app_process 内用 Unsafe.allocateInstance 创建无构造器对象，只调用已核实不读实例状态的 B/F/H/W，**不执行 m6.e 构造器、X、ROM update 注册或服务初始化**。此做法只在诊断源码中，生产 APK 不含该诊断类。g6.f.G/v/p 和 n6.e.a 的系统服务上下文分支本轮为 smali 转写回归，不冒称已经执行原系统服务全链。

最终 `:app:assembleDebug :app:lintDebug --offline` 成功；lint 为 0 errors / 22 warnings，非“无任何警告”。独立脚本全部五组通过：H5 26、Lifecycle 42、Ledger 55、PCR 73、RecognitionPolicy 11751。新脚本仍禁止混入旧 production .class。

本轮最终开发 APK SHA256：`E734FA096556EDB0D6C86EA2FE970E71F6C1978C56FAA0BE477C4A8F56465AEA`，36,285,265 字节（约 34.6 MiB）。三个外部原包哈希与第 11 节一致，未把整个 ExSystem/Gleaner 打入模块。

设备安装仍 v0.9.3 / code 15 / lastUpdateTime 2026-09-05 11:53:25；隔离测试前后 system_server / SystemUI PID 均为 5999 / 8091,21580。本轮无重启、模块安装、微信/QQ Hook、实际页面采集、通知增删或云请求。

### 12.4 OS4 系统采集通道继续核验

本轮只读本机已反编译代码，未在用户页面调用采集探针：

- `contentcatcher_trace/jadx/sources/z/j.java`：uiAgentType=0 为采集。catch_way=-1 走 AICollectorController.buildXMLRequest；0 为应用内 AccessibilityNodeInfo 树；1 为 View 树；2/3 为指定文本的节点查询。3 不是 JavaScript 执行通道。uiAgentType=1 是向输入框注入文本，不能当采集使用。
- `miui_framework_smali/com/xiaomi/aicollector/XMLRequest.smali`：实际实现采集普通/虚拟/delegate View、序列化 XML；额外参数读取 displayId/TargetActivity/IncludeMiuiInfo。已检查路径未发现接受调用方自定义 JS 或读取 __route__/__appId__ 的实现。内部 prepare 5 秒超时，抓树有 20ms 分支预算；与 ColorOS ViewExtract 的 HTML/route 协议不同。
- `jadx/sources/s/e.java` 的旧 WebViewController 已有应用进程内 JS 能力，但采集表达式硬编码为 document.body.innerText；配置中的 #urls 是过滤器，不是传入脚本。加载监测是 2 秒起步、1.5 秒间隔的有界重试，不能直接称为零功耗等价通道。
- `WebViewCatcher` / `DecorateContentParam` / UIAgent 分发的已读实现，未证明 system_server 只改配置就能执行 ColorOS 任意采集 JS。不能因存在 evaluateJavascript 包装器就把跨进程调用链写成已接通。

这些是具体已检查接口的结论，不是“OS4 所有替代方案都已穷尽”。真实页面来源、云 H5/RUS 通道、观察、原候选缓存与卡片 ledger 的宿主对接仍是下轮重点。

## 13. 系统采集实测、原 WebView 脚本及有序解析器（开发代码，未部署）

本节包括之后“继续”轮与“务必仔细”汇报续查。尚不能称为完整复刻；不按新增类数或断言数提高端到端百分比。新增共享类已编进开发 APK，但**尚未接入自动采集入口**，不是手机上的识别问题已修复。

### 13.1 OS4 UIAgent 的独立测试页实测

先核对 `miui_framework_smali/miui/security/DataHub.smali` 的 `captureScreenContent`：非 null 且非空的 packageNames 进入指定 token 分支，无匹配只回报 no valid callback；null/空数组才枚举所有客户端。JADX 中反向的 null 条件不可信。探针硬编码 fixture 包名，只接受其 UID 和两种测试 Activity；本轮始终传单个 `io.github.mio.autopickupfixture~10483`，没有全局采集。

重新在全新目录编译已有 ContentCatcherProbe，仅将诊断 DEX 推至 `/data/local/tmp/mio-uiagent-fixture-probe.dex`；SHA256 为 `9DCA438F75DDD7C9E7A812DB2C0432EFCEF010AB2E0AC81739DE7B5447965F1C`，本地/设备相符。启动已经安装的 `.WebPickupActivity`，未启动微信或真实订单页。

- -1：冷启动首次约 56ms 回调，只有 WebView 容器；加载后再次约 50ms，包含虚拟节点、取餐码 0521、商品草莓摇摇奶昔（冰）。首次空树不能当作该模式永远没有 DOM 文字。
- 0：约 44ms，应用内 AccessibilityNodeInfo 提供页面文字和节点。
- 1：约 19ms，普通 View 树只到 WebView 容器。
- 加载后的 -1/0 均没有实际的 `pages/order_detail/take/index`、`gh_mio_fixture_mixue` 或订单 query。可见说明文字中出现变量名称 `__route__` **不代表返回了变量值**。

这些时间是几次测试回调的耗时，不是功耗测量，也不是性能稳定性保证。结论限定于已测 OS4 UIAgent 模式和此独立页面，不能由此断言所有其他接口都不存在。仍不能把其 XML 文本直接冒充 ColorOS resultType 4 协议。

### 13.2 脚本原文迁移与执行范围

从 `E:/MIO/ColorOS16/system/system/framework/oplus-framework.jar` 用 baksmali 单类反编译 `android.view.viewextract.WebViewExtractHelper`，新增 `oplus_webextract_smali` 证据目录。原 JAR SHA256：`3B47A02BEC547B3218F8A9FF94E11BB443E985B9B980314A9E0BEDD82DF8AF78`。

新增共享类 `ColorOsWebProtocol`，12 个字符串字面量直接取自原 smali，提供只读 resultType 0～5 的脚本和原拼接方式：页面 ID、outerHTML、route 限定的 body.innerText、传统节点与小程序节点。包含原 Alipay hash 解析、微信 route/appId/query、wx-root-portal-content 文本的 trim/filter/前置拼接。没有加自制正则、全局文本去重或 MutationObserver。Type 6 的 wx.redirectTo 会改变页面，未暴露到此只读接口。

本轮对原框架方法生成的脚本做了 30 次逐字对照，包括三种路径列表和 8 种布尔组合、引号/反斜杠/换行/%s 等转义。**这是脚本生成对照，不是执行脚本后的真实 DOM 对照。** 诊断中用 Unsafe 分配仅覆盖 evaluateJavascript 的 CaptureWebView 截取参数，未执行 WebView 构造器、创建 renderer 或连接任何页面。Unsafe 与该类只存在独立诊断 DEX，不进入生产 APK。

### 13.3 原 i6.l.o/p 有序 WebView 结果解析

新增共享类 `ColorOsWebTextParser`，依据 ExSystem classes3 `i6/l.smali` 的 o/p 和 `i6/j.smali` 状态字段转写：

- 接收单组数组或框架 batch 中的数组字符串，按输入顺序逐组处理；不把多个 WebView 任意摊平。
- 至少 5 字段才处理；query 仅在长度恰为 6 时读取，否则保留原字面量 `null`。该层取索引 3 的微信 ID，索引 4 并不是此方法设置的 ID；不能擅自统一替换。
- 当前文本为空或规则路径列表为空时不加入；上一条路径已在白名单中时，新路径也必须在白名单中。上一条路径 useCloud=true、新路径 useCloud=false 时拒绝该条。useCloud 仍是原规则标记，不改称本地模型许可。
- 上一条路径非空且不在白名单时，拒绝空的新路径；上一条路径空时，该层并不独立做最终白名单/品牌鉴权。**因此此解析器不能直接授权发卡，必须继续走原页面 gate。**
- 接受后更新 href/route/query/微信 ID 并追加该条文本；重复文本照原版保留。
- batch 中途 JSON 损坏时停止，保留已经接受的条目，不自创“跳过错误继续拼接”。

额外宿主保护与原决策明确分开：输入上限 1Mi 字符、batch 上限 64，超限整批拒绝且不截断后继续解析；适配器返回 null 路径列表时不处理。没有把限制宣称为 ColorOS 原阈值。

### 13.4 验证、部署及未完成项

新增 `WebProtocolAudit`，在独立 app_process 直接调用**未修改 ExSystem APK** 的 i6.l.o（包含 p），新建原 i6.j/m6.k/m6.n；只初始化诊断主 Looper，不启动 OEM 服务、请求采集或操作通知。918 组原方法输入对照全部一致，覆盖初始路径、不同新路径、useCloud 组合、字段数量、JSON null、重复/乱序 WebView 和损坏 batch。

最终新套件汇总：**5544 个断言 / 918 组原解析器输入 / 30 组原脚本生成对照**。三者不是相加后的真实场景数。连同之前五套，完整隔离脚本六套均通过：H5 26、Lifecycle 42、Ledger 55、PCR 73、RecognitionPolicy 11751、WebProtocol 5544。D8 增加独立 compile-classpath JAR 解决共享接口解析警告；生产类仅作编译解析，不作为诊断程序输入，原诊断类白名单仍保留。

`:app:assembleDebug :app:lintDebug :testapp:assembleDebug :testapp:lintDebug --offline` 全部通过；模块 lint 0 errors / 22 warnings，测试 App 0 errors / 3 warnings。共享源码在 app/testapp 使用相同目录，测试 App 开发版本号升至 4 / 0.3.0，但没有安装该测试包；专门执行原 JS 的真实 WebView 测试 Activity 仍待实现，不把旧 fixture 的自制页面脚本当作该项已通过。

最终开发模块 APK：36,285,319 字节，SHA256 `8199C344CA995225CF85923F9BC3C4D42B6A1FD2E61744D68811696362568DA9`。设备实际安装仍模块 15 / 0.9.3 / 更新时间 2026-09-05 11:53:25；fixture 3 / 0.2.1 / 更新时间 11:12:53。本节操作前后 system_server / SystemUI PID 均 6032 / 8376。无模块或测试 APK 安装、重启、作用域修改、真实订单采集或云请求。启动旧 fixture 可能触发现有运行模块的测试卡逻辑；隔离 audit 本身不发/删通知，不能把两类动作混为一谈。

仍缺：OS4 小程序实际 route/DOM 的可信跨进程入口、原多窗口/可见性选择的宿主适配及真实 DOM 对照、原前台候选缓存与 ledger/通知精确关闭的连接、RUS/H5/观察通道的完整接入与真机端到端验收。不能用这次原方法通过的数量掩盖上述缺口，也不能恢复猜 route 来绕过发布限制。

## 14. 真 DOM、原 PCR 与系统 Binder 演练（之后各轮，仍未部署生产模块）

本节补记第 13 节之后已经执行、但当时未写入报告的实验。`ColorOsWebViewClient` 是共享的一次性应用进程客户端：仅执行原只读 type 0～5；支持标准 WebView 或受约束的反射回调接口；拒绝歧义重载、type 6 导航、超过 1Mi 字符结果；5 秒以内超时、取消、失效页面和重复回调保护。没有 Observer、常驻轮询、JS interface 或网络。

`OriginalPcrFixture` 从手机已安装模块读取原 PCR asset，校验 SHA256 `6aba211cc9499c70b986dcbcef8669999211af1a8b49e828c4a7299e9e9e9cf0b4`，在 fixture 私有 code cache 加载未修改 PCR，只调用本地 `oderInfoExtract`，不初始化 ONNX/云服务或发卡。testapp 使用 Gson 2.10.1 提供原宿主依赖。

`DomAuditActivity` 的第一阶段 **46 项通过**，run `ee027e99-e11e-4176-99a2-f2bcc8f9fd23`：真实内存 WebView 页面、原 JS、原 i6.l.o/p 转写解析、原 PCR waiting→666→0521、商品名/前导零、实际 wx ID 与 gh ID 区别、路径白名单、portal、HTML/节点协议、支付宝边界及异常保护。不是微信实测；ONNX 没有在该套件运行。

`UiAgentDomProtocol` 是 OS4 传输适配，**不是 ColorOS Binder 的原字节协议**。SecurityManager/DataHub 保留系统鉴权和非空单目标 token 分发；扩展固定只读请求包含版本、nonce、目标 UID/Activity、单次 5 秒时效；结果经只读 SharedMemory 返回，接收方验证 Binder 发送 UID、nonce/Activity/token、长度及只读保护。不传任意 JS，不写页面到公共文件。

第一阶段 `UiAgentDomFixtureActivity` 仅在本 Activity onPostResume 注册自己的 UIAgent token；onPause 只注销自己。系统 caller UID 实测 1000。正例与 expired/navigation/nonce/activity 五种不同用例通过（happy 重跑一次）；这只证明跨进程传输，**不是微信自动加载入口已经接通**。

本阶段升级 fixture 至 4 / 0.3.0。升级前旧 3 / 0.2.1 APK 保存于 `diagnostics/device-backups/fixture-v3-57f74364f3dc44b9996fba16a0109044/fixture-before-dom-audit.apk`，SHA256 `37C7B4828D1A2072F5A39671BF4C34F9B52EF368D233E6384ED23BC00B361AB8`。生产模块仍 15 / 0.9.3 / 11:53:25，未安装开发模块。

## 15. ColorOS 系统→微信原分发链、窗口选择及 OS4 独立载体

### 15.1 “没有 LSP Hook 微信”实际依赖什么

本轮继续以 baksmali 核对 `oplus-services.jar/classes3.dex`，新增 `coloros_trace/oplus_viewextract_service_smali`。原 JAR SHA256 `BCA5F72C4DAF7A5AAACD78E5B8F82431CC371169DEE6CC7AB42F87170BCE2180`。

原链路可明确定位为：

1. ExSystem `i6.l.g` → `ViewExtractSDK.requestSpecificViewExtract` → `ViewExtractProxy` 设置 feature=5、activityName、token → `OplusActivityTaskManager.requestViewExtractData`。
2. `OplusActivityTaskManagerServiceEnhance.requestViewExtractData`（smali 8060）先由 ActivityManagerInternal **enforceCallingPermission("com.oplus.permission.safe.WINDOW")**，再转 `OplusViewExtractManagerService`。
3. 服务按 ActivityRecord 选择目标。`requestViewExtract`（smali 999）取 `activity.app.getThread()`，`IOplusApplicationThreadImpl.asInterface`，调用 `setViewExtractData(bundle, activity.token)`，保存回调映射。
4. 应用进程 `OplusActivityThreadExtImpl.onTransact` 的 **10008** 分支读取 Bundle / Activity token，投递主线程；调用 `OplusViewExtractManager.extractViewBundle` → `SpecificViewExtractHelper` → `WebViewExtractHelper`。
5. 同进程框架获取目标 Activity 的窗口/View，调用小程序 WebView evaluateJavascript（或配置类/方法的反射适配），读取实际 `__route__`、`__appId__`、`__queryString__` 与路由限定的 body/portal 文本；结果经原解析/规则/PCR/候选生命周期处理。

因此它不是从外部无条件读取微信 DOM，也不是靠 LSP 修改微信业务方法：**OEM 框架本身就运行在微信进程内**。仅给另一个 APK system UID 不会自动补出这个客户端。小米的 UIAgent 已有分发骨架，但 stock XML 不是该原 JS 协议。

### 15.2 原窗口/WebView 选择与批次到达顺序

新增 `ColorOsWebViewSelector`，依据原 `WebViewExtractHelper.smali` 336/420/515/608/995 等方法核对：正向可见 DFS；匹配 WebView 后默认不继续其子树，enableWebGroup 才继续；last-only 则按窗口及子节点逆序，遇到第一个匹配立即停止。ignoreViewVisible **只作用于逆序分支**。标准 WebView、精确配置类、带 WebView/Webview 名称及两参数指定方法三类匹配顺序保留。

新增 `ColorOsWebViewClient.requestBatch`，按原 `reportBatchJsResult` 的**回调到达顺序**形成数组字符串，不按请求编号重排。全批完成才返回；宿主额外保护为超时/失败/取消拒绝整批、释放子请求、不发送部分旧页面。原静态全局 sResultType/sBatchMap 没有照抄成跨请求共享状态。

选择器宿主上限：64 roots、8192 nodes、128 层、32 个 WebView；超限无部分结果。测试中显式提供的可见性布尔属于遍历模拟；不能把这些断言当成已经调用原 ROM 可见性方法的真机对照。

### 15.3 OS4 getRootViews 限制与经核实的窗口快照适配

第一次独立组件装载成功，但 `getRootViews(IBinder)` 被 OS4 hiddenapi **max-target-r** 拒绝。组件返回 UNSUPPORTED；正例探针因此失败（NoMemory），不是 SystemUI/system_server 崩溃。最初诊断 main 未捕获断言，导致一次 root app_process AndroidRuntime 测试进程退出；随后改为输出 FAIL 并 exit(1)，不把测试断言伪装为宿主崩溃。

继续从小米 framework.jar/classes4.dex baksmali 提取 `WindowManagerGlobal`、`WindowInspector`、`View` 至 `contentcatcher_trace/window_probe_smali`：

- `WindowInspector.getGlobalWindowViews` 是公开接口，直接返回当前进程 `WindowManagerGlobal.getWindowViews()` 的 mViews 顺序快照。没有监听其他进程窗口。
- `getRootViews` 的原筛选条件：params.token 非 null；直接等于 Activity token，或 type 在 1000～1999 且指向同 Activity 根窗口的 window token。不是凭包名或遍历全部页面猜测归属。
- `getActivityToken` 和 `View.isVisibleToUser()` 在该机仍允许受保护反射访问。没有降低 targetSdk、关闭 hiddenapi 检查或增加全局豁免。

`ColorOsActivityCapture` 从公开快照按上述 token/附属窗口条件筛选，原生 isVisibleToUser，再原 WebView 选择/脚本。公共快照不能取得 OEM mLock，因此复制前后检查窗口成员及 token/type 是否变化，变化拒绝 STALE，不轮询重试；这项同步差异明确保留，不冒称原方法逐字执行。除明确的独立 fixture 外，FLAG_SECURE 页面额外拒绝。

### 15.4 独立载体及实际验证范围

新增 `collector-carrier` APK（`io.github.mio.collectorcarrier`）及仅编译签名用的 `os4-api-stubs`。前者只有代码，无 launcher/service/provider/receiver/权限/自动启动；入口类签名与小米 `InterceptorFactory` 所需的 `com.miui.contentcatcher.Interceptor(Activity)` / IInterceptor 一致。**构造器硬性只接受测试包**，尚不接受微信。

载体通过原 `createPackageContext(com.miui.contentcatcher, INCLUDE_CODE|IGNORE_SECURITY)` 的 ClassLoader 创建手机中未修改的原 Interceptor；普通请求/生命周期转发原实现，仅固定扩展协议交给 ColorOS 采集客户端。检查过所有五个 DEX，compile-only 的 `miui.*` 系统接口没有打进载体 APK。没有复制或替换系统 ContentCatcher APK、签名或系统权限。

`UiAgentDomFixtureActivity --ez use_carrier true` 当前仍是**测试 App 显式装载**载体并注册自己的 UIAgent Binder；真正的 InterceptorFactory 系统自动装载/定向重定向尚未实施。不能把这个测试写成已在 system_server Hook 或微信内工作。

最新真机验证：

- DOM/原 PCR/选择/批次保护/窗口 token 边界共 **63 项 PASS**，run `f9800494-16b2-4d49-9307-bee3a660b468`。
- 载体模式下 happy、expired、navigation、nonce、activity 通过。原生 Activity-token/visibility/窗口查找 → 原 JS → 只读跨进程结果真实返回 0521/生椰拿铁及 wx ID、route、query。
- stock 转发测试保留原实现 `Not allowed when window set FLAG_SECURE` 拒绝、没有扩展结果。**这是安全窗口拒绝行为通过，不是全部小爱手动操作验收**；第一版测试错误地期待 secure 页面返回 XML，已纠正。
- 另开真实 PopupWindow/WebView，底层 0521、弹层 9402/弹层测试拿铁，`popup` 探针成功只读取弹层 route/query/商品，证明附属窗口进入逆序选择。没有截图或采集真实微信页面。
- 最终三 APK assemble/lint 成功；六组隔离 audit 再次全通过（26 / 42 / 55 / 73 / 11751 / 5544）。没有 ONNX/云下发/真实通知端到端验收。

开发模块 SHA256 `41476B1B8244E15468D5A963276F9EF015DD2C8182D07D8341F759B2D944AF6D`；载体 `5486DD6CF50BFA7AA90974C1FAA2489F8585F0783DA0E11AD29C81C8FCF098A3`；测试 APK `F31AA181ED4D00558995FEE6F1AD393464D78D066536E62CC95320D97F8B7B0E`。载体约 2.4 MiB，已安装测试；原生产模块没有升级。本轮测试基准 system_server/SystemUI 5903/8231，测试后仍相同；这不是长期稳定性或零功耗保证。

下一缺口：系统侧限定目标的自动装载和可回退验证；实际小程序类/ID/路由绑定；事件触发及原候选缓存/ledger/规则云更新的完整连接。此处不提高虚假的“100% 移植”比例。

## 16. 系统自动装载候选与暂离设备时的准确状态

继续核对小米 `services.jar/classes3.dex`，baksmali 输出于 `contentcatcher_trace/loader_pm_smali`。实际入口是 `com.android.server.pm.IPackageManagerBase.getPackageInfo(String,long,int)`（1507），PMS 的 IPackageManagerImpl 继承它；方法仅委托 snapshot().getPackageInfo。此接口本机未混淆，不需要为该接口引入猜测式 DexKit 扫描。

新增独立 `fixture-loader` LSP 实验模块，而非升级现有生产模块。候选 after Hook 仅接受 UID 10483 / com.miui.contentcatcher / long flags=0 / int user=0；原调用异常不改；boot_completed=true 且 `/data/system/mio-fixture-loader.enable` 存在才继续；通过原 PMS 方法查询测试包/载体，检查 UID、包名、APK 签名，返回载体自身的新查询结果。没有改 PMS 缓存字段、签名、权限或 ApplicationInfo。三个累计异常后停止本次启动重定向。

`FixtureLoaderPolicy` 无 Android/Xposed 依赖；`LoaderBoundaryAudit` 在本机 JVM **1799 个断言通过，仅一个合法组合**，覆盖系统/其他/跨用户 UID、微信/QQ/其他包、数值类型不符、null 和参数长度。不等于 Hook 集成已验收。loader 和更新测试 App 的 assemble/lint 已通过。

新增 `NativeFactoryDomActivity`：只创建普通 WebView 和测试 HTML，**没有**显式载体加载、UIAgent 注册、反射或 Hook。探针 `native_*` 仍硬限测试包，目标 Activity 改为此类，以防把早先手动装载试验混为真正原厂装载。冷启动该页后 `native_stock` 成功保留原 FLAG_SECURE 拒绝。期间几次探针失败时用户已经切页；返回 REJECTED/ForeignSender 被拒绝，不能当作桥接成功或真实采集故障。持久化 page=READY 不是前台证明，之后必须核对实际 topResumedActivity。

通过手机现有 **Vector CLI**（`/data/adb/lspd/cli`，2.2 / code 3110）做了两项限定变更：为新 `io.github.mio.fixtureloader` 添加 android/0 作用域，并启用此新模块。未写/覆盖 LSPosed 数据库；原 AutoPickupIsland 作用域仍只有 SystemUI、voiceassist、aiasst.service、aicr，没有微信/QQ。

用户随后表示临时拿走手机，等会再连接。因此当前状态为：**新 loader 已安装并启用，但 enable 文件未创建、没有执行重启、未在运行中的 system_server 安装该 Hook；现有生产模块未升级。** 自动系统装载与该模式下回退尚待重连验证。此前测试已证明退出显式载体模式、重新启动普通 fixture 客户端仍正常，但那不是 system_server 重定向回退验收。

从用户拿走手机的消息起，停止所有设备操作；继续本地 baksmali 全链路研究。不能替用户把“暂时没设备”当作整个项目已完成。

## 17. 19:49～19:54 重连：真实系统自动装载和回退通过

用户重新连接并授权利用设备后，先在 enable 文件不存在时重启。第一次系统正常启动，但 loader 没有装载。与本机已有系统模块的 CLI 作用域比对发现：此 Vector 使用 **system/0**，不是 android/0。仅通过 CLI 对独立 fixture-loader 执行 scope set system/0；再次重启，日志 `MioFixtureLoader: installed, fixture-only; no redirection without enable sentinel after boot` 确认 Hook 载入。两次均未在启动阶段开启重定向，未写 Vector 数据库。

系统启动完成、原 `native_stock` 基线通过后，短时创建精确 `/data/system/mio-fixture-loader.enable` 空文件，权限 0600。冷启动 `NativeFactoryDomActivity`，每次探针前核对 topResumedActivity：

- **native_happy PASS**：页面自身没有载体加载、反射、UIAgent 注册或 LSP Hook，仍通过系统 InterceptorFactory → 独立载体 → 原 UIAgent 分发完成真正 WebView 原脚本采集，验证 0521 / 生椰拿铁 / 实际 fixture route / wx ID / query 及只读内存。
- **native_stock / native_expired / native_navigation / native_nonce / native_activity 全 PASS**。stock 是原 FLAG_SECURE 拒绝保留，不是全套手动小爱业务验收。
- 测试进程 `/proc/PID/maps` 确认 collectorcarrier APK 确实映射，不再把显式自加载当作系统工厂证明。

随后立即执行回退：enable 文件用 `mv -n` 移为 `.disabled`，CLI 停用**仅** fixture-loader，force-stop **仅**测试包。冷启动同一普通页面，**native_stock 再通过**；maps 包含原 `/product/app/ContentCatcherOS4/ContentCatcherOS4.apk`，无 collectorcarrier。最后结束测试进程。测试前后 system_server / SystemUI PID **5912 / 8259** 未变。当前已加载的 Hook 仍存在，但无 enable 标记不会改返回；下次启动停用模块不载入。

操作中一次带 `if ...; then` 的远程 su 多层引号命令因 shell 语法失败，未创建标记；随后改为独立 test/touch/chmod 命令。回退脚本也修正为单命令调用，并真实执行成功。没有通过关闭 SELinux、修改系统 APK 或移除鉴权来规避问题。

此次载体 SHA256 `5486DD6CF50BFA7AA90974C1FAA2489F8585F0783DA0E11AD29C81C8FCF098A3`；loader `FE34F30C34482B3A6E11EED2E7C48B3DFF911DF27041AE538B5D249FBD921794`；增加普通 NativeFactory 页后的 fixture `AFCC1BCB6F1FCADBED06DF4EF6FF8CB3F4532FCFA230B2978F92E191C438B5EE`。生产模块仍未安装开发版本，作用域复核仍仅原四项，没有微信/QQ。

这解决了**测试包上“缺失应用进程客户端如何通过 OS4 系统入口自动装载”**的原型验证。真实微信多进程/XWeb、适用版本与原 RUS 选择、回前台/切页/确认去重等策略尚需接入验证；不能据此称全链路完成、零封号风险或零功耗。

## 18. 补齐原 XML 的应用版本 → WebView 类名策略

继续逐方法核对 ExSystem `m6.e.I / m6.p / m6.p$a / m6.h.c,E / i6.l.k`，新增共享数据类 `ColorOsWebViewNames` 并接到 RuleRepository → ColorOsRecognitionPolicy。内置 XML 的支付宝项是版本 3471 起 `myweb_jar.c4`、3411 起 `myweb_jar.t3`；内置此节无微信自定义类项，不能因此编造微信类名。

保留原规则：属性名为 **miniVersionCode**；包名和版本属性不 trim；item 文本 trim 后按分号拆分、保留顺序和重复；版本组稳定降序，取首个不高于实际已安装版本的组，不合并旧组；同包后续 XML 块替换旧块；i6.l.k 在已安装版本 <=0 时先返回空。仅加载策略数据，不立即启用任何新的类加载或页面采集。

另外发现原 `I` 的 closing-tag 检查发生在循环末的 next() 之后，空 webviewname 元素有意外的游标推进行为。移植版没有擅自改写为常见 XML 遍历；加入这个边界与缺失属性、非法数字、重复版本、空列表、Long 上下界对照，并直接执行未修改 I/p/p$a/h 方法验证。这里只使用 Unsafe 跳过 m6.e 构造器，不注册原 ROM 更新服务。

assemble/lint 三项目成功。六组隔离套件全 PASS：H5 26、生命周期 42、ledger 55、PCR 73、识别策略 15734（raw comparisons=11623，规则60）、Web协议5544。新增计数包含 XML 游标检查，不代表新增数千个真实业务场景。此次未装 APK、未修改采集开关或作用域，未获取真实微信订单。

本次审计开发模块 SHA256 `BAFE40D5FDFCFEE4D46441C68DDE15E1DA7E139AC4A31A8122150FC16873EBFC`，36,285,891 字节；隔离诊断 DEX 为 `diagnostics/audit-build/bfe2408fe6da48ce99b4b24ac6357685/dex/classes.dex`。新共享类导致本地载体/fixture 重建，但没有再次安装；第17节哈希仍是实际系统装载测试用版本，不混用为最新构建版本。

回退脚本进一步改为独立 GUID 后缀的 `.disabled.*` 标记，防止以后重复演练时固定 `.disabled` 已存在、mv -n 导致 enable 文件未移走。保留所有旧标记，不覆盖任何用户/系统文件。第一次回退的无后缀 .disabled 空标记仍在。

## 19. 用户明确优先 ColorOS 官方读取器：新增原 DEX 直接执行后端

本轮开始时设备仍在线，仅只读复制安装的微信 8.0.76 / code3141 APK 到 `XiaoAi_RE/wechat_8.0.76_3141/base.apk`，SHA256 `04792EB19A566395A9FABEE9A50BE80245826CB774EC64637A22F7F28ACD4054`。未读取聊天数据库、修改 APK 或注入微信。对 classes8 的 MMWebView smali 核实其继承 XWeb 并保留双参数 evaluateJavascript。随后用户强调应挖 **ColorOS 官方**，因此此 APK 仅作为核验资料，不形成按此版微信写死的适配规则。无新的微信 Hook 或作用域。

继续直接读原 WebViewExtractHelper/Reflect smali，确认原读取器的 methodWithParamCount 先查公有方法、再逐层查父类声明的非公有方法；原回调代理不依赖回调方法名。现有 Java 转写读取端只查 getMethods，确有不完全一致之处（选择器的类判断已遍历 declared，但实际调用端没完整保留）。因此新增 `OriginalColorOsWebReader`，让受保护客户端可显式调用**原 DEX**，而非继续补写这套反射算法。

原字节执行：findWebViewTraversal / findWebViewTraversalReverse；type0/1/2/3/4/5 各读取函数；内部原 evaluateJs / Reflect / 动态代理。原 process 所依赖的 OEM Binder 与全局报告状态不执行；跨系统窗口与请求生命周期仍由 OS4 适配层持有。类加载器与固件 SHA 校验；仅测试包可加载，后台线程复制校验原代码到私有只读缓存，没有 bootclasspath/系统 APK 修改。当前为保留依赖而打包完整 11.7 MB 固件 JAR，仅 testapp 包含该资产；app 和 carrier 未启用新后端。

DomAuditActivity 新 `original_reader=true` 模式增加原方法真实可见性/正反遍历、父类私有接口+混淆回调名、原 DEX 与 Activity token 窗口组合测试；保持报告区最大五行，避免累积报告把待测 WebView 推出可见区域。既有纯模拟测试与原方法步骤明确区分。

本地 app/testapp/carrier assemble/lint 成功；`Verify-OriginalReader.ps1` 验证 APK 中原 JAR SHA/长度与输入相同、编译适配器原方法入口存在、不调用转写脚本生成。**尚未实机通过**：尝试更新测试包之前 get-state 已返回 device not found，命令立即停止，未安装、未启用/重启任何东西。此后不再执行设备操作。

待测测试包 SHA256 `5CF5B44A1B8CA5D939175D74A9ACC5B2DE89A5F7930FD34901A7B137194E8B3E`；开发主模块 `F55B6F221EDA58081D13032B1E2BD3AE469F302CFADC83FBAB7C73121DADE8F0`；本地载体 `159BF8BBE346702DF573AC70E806F6D107C4B3BDEABD1CF34D3029DE940691C2`。三者均未安装。详细边界及重连测试方法见 `ORIGINAL_COLOROS_READER.md`。

## 20. 原读取器重连实测、安全边界修复及双后端回归

用户连接手机后，核对启动完成、enable 标记仍不存在、基准PID5912/8259。只安装 testapp，不重启、不更新生产模块/载体、不改作用域。

初次原 DEX 模式 run `67e57667-2234-41f2-9af8-b2b8ce9780a1` 通过58项后，在人工 ObfuscatedView 先调用 callback.toString/hashCode/equals 的测试失败。此前真正原 DEX 正反遍历、私有父类方法、混淆回调名、OS4窗口适配、各JS类型、真实页面waiting→666→0521、原PCR等步骤均已通过。失败是原 WebViewExtractHelper.lambda$evaluateJs$8 不区分 Object 方法，空/不匹配参数也向 consumer 返回空字符串；hashCode 返回 null 还可能产生拆箱异常。初版外层把空结果拒绝并隔离同步异常，因此此次是测试断言失败，不是系统崩溃。

修复没有修改原 DEX，也没有伪造“官方已解决所有异常”：为非标准 WebView 增加轻量 `CallbackGuardView`。原方法继续生成脚本，实际目标读取方法继续使用**原 Reflect** 按名称、参数数量和继承关系查找并调用；外层校验只读签名/接口和歧义、让传给目标View的代理正确处理 Object 方法并保护消费者异常。标准 WebView 不经过此桥接。该回调保护/额外拒绝策略明确属于宿主代码，不宣传为全字节原版行为。

重新编译/静态验证原资产不变并更新测试包后：

- 原读取器模式 **68 PASS**，run `94c18461-ce21-43d7-a7db-ffbc68bb9ad0`。
- 默认转写模式 **63 PASS**，run `c50412c8-7202-474a-b94e-fb404e07016f`。
- 六组隔离套件 **26/42/55/73/15734/5544 全 PASS**。诊断DEX目录 `audit-build/6312624737b5477ea718f5b4c4a26146`，没有混入生产类，所有生产类从指定开发APK加载。
- 基准PID仍5912/8259；enable标记仍不存在。最终只force-stop测试包。没有真实微信/云端内容请求，没有小米系统进程或微信/QQ Hook 修改。

实际安装的新 fixture SHA256 `19945D1AC99AE89158726E330FDEE6C3735D6807AE4B63A351EA23D3697CF715`；本地开发模块 `1174EFDB9AF01B0E355F90BC89425D6DC0854FDCB3EBBBC8FF4CDCCC087DF7EE`、本地载体 `D46F6ABAB61E912F8006B29597C72BE338EB24329CCF38E31C2926DB39460F76` **未安装**。

尚缺的关键闭环没有减少为“仅UI微调”：原读取器接系统装载载体及真实多进程小程序；原事件/候选缓存/显示去重/确认精确关闭；云策略真正进入新链与全品牌端到端验收。测试数量不等同移植完成百分比。

## 21. 原读取器与系统自动载体接通，并验证版本 XML 真正影响 View 选择

在PID仍5912/8259的同次启动中，只更新测试载体/fixture；未重新启用持久fixture模块、未重启或安装开发主模块。载体后台按需加载原 `oplus-framework.jar`，资产 SHA/长度与固件一致。原JAR由载体提供，缓存属测试包；两处目标包硬限制不变。普通 stock 请求委托系统 ContentCatcher，不加载原JAR；有效请求的首次加载也计入5秒预算，一次进程最多一次加载尝试。切页/销毁使请求代数失效，旧结果不采用。

第一轮普通 NativeFactory 原读取器六用例全通过。随后补上 i6.l.g/i/j smali 的真实差异：type4 才按实际安装版本选择 webviewname；支付宝正文取正向多View；其他正文last-only；appexit、activityexit、原官方测试包的ignoreVisible条件，与type1/type3仅appexit的条件不混用。`ColorOsRecognitionPolicy.webSelection` 是按smali转写的选择分支，不是整个g/i/j服务的原字节执行。XML解析/版本选择保留前述原方法对照。

`UiAgentDomProtocol` 新传递有界类名、读取方法和三个选择开关，载体不再写死选择选项。旧version1无这些字段时保留旧默认；错误字段类型和超限在加载前拒绝，仍不接收任意JS。`NativeFactoryDomActivity` 新可选 `$a` 容器名不含WebView，隐藏真实DOM后端，回调接口方法名为a；配置通过原规则格式、查询测试包实际安装版本、经同一选择策略与IPC进入原DEX。无匹配类返回UNSUPPORTED，版本匹配则实际读到0521/生椰拿铁/route/query，同时通过回调Object方法保护。这不是预置结果字符串或真实微信多版本验收。

新增可重复真机实验脚本 `Run-NativeOriginalCarrier.ps1`，本轮完整PASS：基线 stock；载体装载后的 stock、过期、type6、错Activity、错误开关类型、257类/129字符方法拒绝，且maps尚无原JAR；有效DOM和nonce校验；maps出现核对SHA命名的原JAR；无匹配/匹配XML类用例；最终stock仍保持原FLAG_SECURE拒绝。finally移走本实验enable标记、停用独立模块、结束测试进程；再冷启动只加载原ContentCatcher，maps无carrier/原JAR。这只验证stock安全拒绝未被改写，不等同整个小爱手动识屏路径验收。

app/testapp/carrier assemble+lint及两份原JAR包装核验成功；六组隔离套件26/42/55/73/16935/5544全PASS。识别策略新增1201项为smali分支回归，原方法raw comparisons仍11623、规则60；不以增加计数换算进度。诊断DEX `audit-build/d1b71502001c4c12a667c5633f0c4de8/dex/classes.dex`。另原读取器68PASS重测run `40bea090-231d-4fcb-b17e-a35071f93008`。

实际安装最终载体 `313B7A93BDBD79CCEECA11086649B7BD11824BAD05C767C5A3D8896057A518F5`（7,396,734字节）、fixture `14051255CA14D4089CE08A262BA045D8996E5767981026D0640982324568C5CE`（9,954,607字节）；开发主模块 `9F09577FF0C117A790EC116245A013265D725CF124474121FAEB5500AA07763E`仅推到隔离审计路径，未安装。生产模块仍code15/v0.9.3、lastUpdateTime11:53:25，作用域仍仅SystemUI/voiceassist/aiasst/aicr，无微信/QQ。系统PID未变。

此次解决的是“原读取器 + OS4系统自动装载 + 已解析版本配置的IPC使用”的**测试包组合验证**。尚缺真实应用的包可见性/客户端装载、多进程与真实小程序，完整原事件/候选状态/确认去重/显示决策，以及实际RUS更新进入新链。当前fixture声明了carrier查询可见性，不能据此假定微信也能直接创建其Context。不能宣称100%、全版本、零功耗或零崩溃风险。
