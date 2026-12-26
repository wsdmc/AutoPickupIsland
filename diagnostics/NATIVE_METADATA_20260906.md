# OS4 live-View 额外信息：已实现的部分和边界

## 实现

`shared/.../coloros/ColorOsViewMetadata.java` 是主模块和测试 APP 共用的读取器。
依据本地 baksmali：

- `native-framework-smali-20260906/android/view/ViewExtImpl.smali:4049`
- `native-framework-smali-20260906/android/view/viewextract/OplusViewExtractManager.smali:2063`

字段：extraClassName、getBoundsOnScreen、getVisibleBoundsOnScreen、
isVisibleToUser、isVisibleToUserIgnoreRoot、DecorView rootHashCode；ImageView
额外带 scaleType/imageMatrix，不读取位图或文字。

真实附着状态、windowVisibility 使用 Android 对应公开接口；祖先 alpha /
transitionAlpha / visibility、DecorView 例外、globalVisibleRect 按原版逻辑处理。
屏幕坐标调用框架 getBoundsOnScreen(Rect)，不做 left/top 累加近似。
反射成功/缺失均按类加载器缓存；失败省略能力字段，不伪造 true。
主线程限制、256 祖先上限、null/异常保护；无 Hook 注册、计时器、IPC、
窗口扫描或长期 View 引用。调用方仍必须承担来源窗口、FLAG_SECURE、
密码及 assist-blocked 的过滤，本工具不构成有权限的采集入口。

## 手机测试

测试 APP 更新为 0.3.1/code5，主模块仍为已安装的 0.11.1/code23。
旧测试 APK 已备份 `installed-backups/fixture-v4-before-native-metadata-20260906.apk`。
只打开测试包自有的非导出、FLAG_SECURE、无匹配取餐规则的 Activity；
结束自动关闭。未重启系统界面/手机、未修改确认记录、未捕获商家页面。

`Run-NativeMetadataAudit.ps1`：42 项断言通过，
`capabilities=OK:visibility=true:bounds=true`。覆盖真实附着/布局、空/非主线程、
透明自身/祖先、INVISIBLE、转场透明度、屏幕外裁剪、恢复可见、
DecorView 可见性例外、脱离窗口、缩放旋转坐标、图片矩阵、抛异常的 View、
独立 Dialog 窗口和同页延迟更新。

第一次测试停在图片矩阵断言：测试 ImageView 没有 drawable，系统返回单位矩阵；
修正测试数据，给出有固有尺寸的合成 ShapeDrawable 后通过。
没有为通过测试而修改生产读取器的图片逻辑。

后续追加“主 Looper 不存在也拒绝”保护后复跑，未正常返回，检查时手机
前台已切到微信。已主动 force-stop **测试包**结束（instrumentation 的
Process crashed 回执来自此主动终止）；没有强拉前台重测，不能把这一轮
算通过。测试入口后补15秒单次超时保护，防止 startActivitySync/idle
等待无界；补丁已构建，尚未实机复跑。该计时器仅存在于显式测试入口，
不在日用模块路径。

## 不冒充已经完成的内容

- 42 项为 OS4 真实合成 View 测试，**不是原 ViewExtImpl DEX 的逐输入差分**。
  原节点选择器既有 899 组 DEX 差分是另一层证据。
- 读取器已编入本地待安装主包，但目前没有生产调用点；商家树还使用
  AssistStructure 路径。没有扩大 factory loader 的微信/同签名 fixture 范围。
- 本次延迟/弹窗检查只验证读取能力，不等于 OEM 触发、PCR、状态去重、
  小米通知点击确认全链路已贯通。
- 官方退出/返回采集涉及旧 Activity 窗口与任务身份，不是简单替换延迟参数。
  日用版进入/有限重采样保留；原 DEX 8 项早退测试加入标准隔离回归列表。
- 后续若接入商家，仍需有边界的原生协议/窗口快照和真实 E2E 测试；
  不能仅把元数据读取器的存在称作“补齐 ColorOS 全链路”。
