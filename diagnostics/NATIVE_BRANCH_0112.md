# 0.11.2 原生控件树分支审计

## 依据与范围

用户的肯德基只是例子，没有要求安装该商家 APP。依据实际下载的
`rus-sys_aifluid-20260702-verified.xml`（MD5 b90ee6135c757746e77db08aaba29592）处理全部匹配规则。

独立 APP 共有六个，但不能一概称为六个原生控件分支：

| 包名 | 分支 | Activity 数 | ignoreVis=true 数 |
| --- | --- | ---: | ---: |
| com.lucky.luckyclient | 控件树 | 4 | 2 |
| com.mxbc.mxsa | 控件树 | 3 | 2 |
| com.yek.android.kfc.activitys | 控件树 | 12 | 10 |
| com.mcdonalds.gma.cn | 控件树 | 3 | 1 |
| com.starbucks.cn | 控件树 | 4 | 3 |
| com.heyteago | WebView / Luggage | 2 | 0 |

规则存在不等于对应商家实机全链路已通过。喜茶 GO 需要真实网页路径及读取适配，不能把 Activity 或 Assist 文本冒充 DOM。

## 原版 smali 链

来源 `C:/Users/a1510/XiaoAi_RE/coloros_trace`：

- ExSystem_full_smali/i6/g.smali：m6.k.B/isWebView 选择 i6.l 或 i6.b。
- ExSystem_full_smali3/i6/b.smali：f 请求 ViewExtractSDK.requestViewExtractTree；参数 ensureAssistStructureIfNeed=true、useCurrentActivity=true、assistTimeOut=5000。
- b.a 从 m6.k.m(activity) 取得 ignoreVis，传入 f/h。
- b.h 按前序遍历选择节点：ignoreVis 或 k6.f.c 元数据成立；排除特定空容器；宽高均正。父节点未选择不阻止遍历子节点。
- k6.f.c 读 extras.isVisibleToUserIgnoreRoot；b 读 extraClassName；a 读 getBoundsOnScreen。
- b.c 仅把 ViewNode.getText 写入 j6.a；g6.f.B -> g6.b -> j6.a.a，过滤 TextUtils.isEmpty。描述信息参与筛选但不是文字替补；没有 HTML aria-label 替补或额外中文关键词门槛。
- b.i 每个窗口后迭代累计 NodeData 列表，因此多个窗口会重复此前窗口内容。本补丁保留这个实际顺序，不做全局 distinct。

新用 baksmali 提取的 framework 两类位于 native-framework-smali-20260906：
ViewExtImpl.isVisibleToUserIgnoreRoot 检查 attach、祖先 alpha/transitionAlpha/visibility、DecorView 特例、getGlobalVisibleRect；
OplusViewExtractManager.appendViewExtractInfo 写入可见性、实际类名、全局矩形等元数据。
这些不等于 Android 通用 AssistStructure 自带的完整能力。

## 本次修改

- 新 ColorOsNativeExtractor，仅供 XML 匹配且 isWebView=false 的 APP 使用；读取器参数使用该 Activity 的 ignoreVisibility，不写品牌例外。
- 核对回调实际 Activity，与前台 task 快照一致才接受。
- 原文本/控件过滤、前序顺序、重复项、多窗口顺序对齐原版；不再用描述/HTML 补文字。
- 普通 OS4 AssistStructure 缺少原元数据时使用自身及祖先的 visibility/alpha 保守判断，并在 Hook 状态显示缺失数量；不声称此后备与原版 getGlobalVisibleRect/transitionAlpha 等价。
- 密码、assist-blocked 子树始终不读取；ignoreVis 不绕过。空节点、异常、窗口/节点/子节点/文本越界安全返回空结果，避免截半段文本误识别；迭代遍历限制畸形循环。
- 原生分支去掉额外 looksLikePickup 中文词门槛，由官方 XML Activity 范围和原 PCR 决定。
- 微信 DOM、通知布局、确认取餐、去重、云同步设置均不改。

## 验证

- NativeExtractorAudit：1811 项断言，899 组节点输入调用未修改 ExSystem i6.b.h 对比；含类型、文本、描述、尺寸、可见性、ignoreVis、顺序、多窗口。隐私与越界项是跨系统安全约束，不冒称原版逐条等价。
- NativeAssistProbe：只允许合成 TeaPickupActivity，实际 requestAssistDataForTask -> 新提取器，返回 18 节点、137 字符；18 节点确实缺少 OEM 可见性字段。不发布、不上传，未安装任何商家 APP。
- 十组隔离测试通过不等于商家实机/通知端到端全部验收。最终版本哈希、安装状态另记 PROGRESS_20260906.md。

## 后续边界

系统页面触发/有限重采样仍为 OS4 适配；原生源进程没有新增 Hook。未把 Oplus live-View 元数据生产端搬进商家进程。
本次解决已确定的输入偏差，不能宣称已补齐全部 ColorOS 原生采集能力。
