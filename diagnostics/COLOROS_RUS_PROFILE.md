# RUS 解包配置与跨系统请求约束

## 当前补充：0.11.1 已完成手机目标 XML 下载和应用

下方0.11.0的“尚无手机修正后请求/应用保险关闭”是历史状态。
手机修正后请求先收到wait to zip，后收到200/SUCCEED、87项配置中含目标。
按生产下载/校验路径取得392597字节归档，提取60094字节目标XML：内部版本20260702，RUS元数据版本2026071400，MD5 b90ee6135c757746e77db08aaba29592。
归档域名rusfs.coloros.com；只应用目标规则，不应用其他系统配置（整体归档本身包含其他文件，不能说从未下载其他字节）。

canApplyVerifiedCloudRules现为true，仅处理完整文本type1。已由同签名诊断instrumentation在真实模块UID内调用生产同步并验证 provider source=rus、活动XML20260702、47官方+4合成规则；独立名单同步91项。
同份XML再次提交unchanged=true且revision不变；随后官方wait to zip没有覆盖当前云规则。
增量type0仍安全拒绝，未实现BSDIFF应用；每日真实到点执行仍未验收。云规则下载不代表云文本订单识别已接通。

已取得的云XML有7条微信规则内容变化；控件树APP为瑞幸/蜜雪/肯德基/麦当劳/星巴克，另有独立喜茶GO为WebView。全局use_observer由true变false。
这份文件不含动画二进制，不能把XML下发当作高清模型已更新。

## 以下为前期追踪记录

来源：`E:/MIO/ColorOS16`，仅供规则请求适配；不修改 Xiaomi 系统属性。

用户确认：若服务要求机型/固件字段，使用此解包配置；不需要则不额外增加。尚未验证服务器是否实际按这些字段筛选。

| 原属性 | my_manifest/build.prop 的值 |
| --- | --- |
| ro.product.name | PJZ110 |
| ro.build.version.release | 16 |
| ro.build.version.oplusrom | V16.1.0 |
| ro.build.display.id | PJZ110_16.0.10.501(CN01) |
| ro.build.version.ota | PJZ110_11.C.93_1930_202608031342 |
| ro.build.oplus_nv_id | 10010111 |

注意：my_product/build.prop 另有基础包 OTA `PJZ110_11.A.01_001_202608031059`。不得混配两份属性；最终请求 profile 应标识选择 my_manifest 作为该解包发布版本来源，不能声称已经运行于原机验证属性覆盖顺序。

`my_stock/etc/extension/com.oplus.app-features.xml` 提供：

- com.oplus.romupdate.url = https://rus-service-cn.allawntech.com/post/
- com.oplus.romupdate.pubkey：X.509 RSA 公钥（不是私钥/用户凭据）。
- com.oplus.romupdate.pubkey_ver = 1602488677852。

## smali 已确认

- utils/g.t 拼接 Query_Update。
- UpdateService$ReqList 包含 productName、otaVersion、osVersion、androidVersion、romVersion、mode、infos 等字段；infos 项为 code/md5。包含字段不等于服务必须验证该字段。
- utils/f.b：请求为 version=4、params=加密 JSON 字符串；protectedKey 请求头；响应读取 resps 对象后解密。
- z/d.d、e0/a、a1/a：AES-256 CTR 随机 IV；AES 密钥 Base64 字符串以 RSA/None/OAEPPadding 加密。protectedKey 为 TEST_SCENE_1 对象，含 protectedKey、version（会话时限标识）、negotiationVersion（公钥版本）。
- utils/g.e 返回 `Android` + Build.VERSION.RELEASE，所以请求体是 **Android16**，UA 中才是裸 `16`。旧转写这里不一致，0.11.0 已修正。
- 请求的 `imei` 实际来自 utils/g.i → g.j → `IdProviderImpl.getGUID(context)`，不是该分支读取 Telephony IMEI。g.j 在 GUID 为空时返回 **64 个 ASCII 0**。utils/f.b 的 `deviceId` 是该字符串经 utils/o.c 计算的 **大写 SHA-256**。
- 0.11.0 只复用这个官方全零兜底，不读 Xiaomi 的 GUID、IMEI、序列号、Android ID，不伪造设备证明。全零字符串 SHA256 = `60E05BD1B195AF2F94112FA7197A5C88289058840CE7C6DF9693756BC6250F55`。

## 2026-09-06 三合一版后续实测

历史：三轮手机 app_process 单次请求（旧 RusQueryProbe.java）均 HTTP 304、无正文。第二轮修正 osVersion=ColorOS16.1.0、msgCode 与 UA；第三轮修正请求头 mode=client_auto。JSON mode 由 sys.ota.test 读取，默认仍为 0。

最新：修正 Android16 与官方 GUID 失败兜底字段后，用 **生产 ColorOsRusTransport** 在电脑 JVM 连续执行三次明确的一次性查询（无重试循环），均 HTTP 200，AES 解密成功，resultCode=1、msg=SUCCEED。第三次携带字节一致的固件 XML MD5 `da6ef5f9fe21b415e703e4df5e0130b2` 作基线对照；前两次 md5 为空。三次都只返回以下 5 个其他系统配置：

- multimedia_mpms_screenoff_white_list
- sys_nms_intercept_blacklist
- sys_coolex_gamedata_wzry
- sys_athena_config_list
- safe_boot_whitelist

**未返回 sys_aifluid_config_list，没有下载或应用上述无关文件。** 不能宣称取餐 XML 最新或已更新。多项字段与执行环境同时变化，因此不能单独断言是 Android16、GUID 或代理中的哪一项造成先前 304。电脑请求未显式改代理；尚无修正后手机端请求。

回包还含 `decentralizeData={strategyVersion,offset,round}`。这是 RomUpdateFilterTask 保存的查询周期策略，不是 XML 内容或动画资源分包。`infos` 实测单项还包含 fileUrl/fileSize，但本份固件 NewFilterInfo 只使用整体 url/zipMd5 + fileName 等已反编译字段；不擅自改为执行单项任意 URL。

新诊断：`Run-RusTransportAudit.ps1` 默认离线，40 个请求、解密边界及清单筛选断言；只有 `-Query` 发一次请求，`-FirmwareBaseline` 可附加上述固件基线 MD5。无真实页面/账户/设备唯一标识，目标固定。JVM 仅诊断时使用本机 BouncyCastle 实现原 RSA/None/OAEPPadding；不把它打包进主模块。成功解密真实响应是互通证据，仍不等于逐指令原 DEX 差分测试。

## 下载、补丁、应用链路（smali 复核）

1. `UpdateService$RomUpdateFilterTask.doInBackground` 先处理 `wait to zip` / `no new version`，前者安排以后再查；不是 HTTP304=最新。`decentralizeData` 只改检查周期。
2. 普通网络更新调用 `UpdateService.j`（约1252）：整体 URL 的 http 升为 https → GET → zipMd5 → `F` 解包。后续 `o` 合并/补丁，`u` 校验目标文件 MD5、写配置数据库。
3. `type=0` 为增量；`utils/g.w` 检查 **BSDIFF40** 头，三个 BZip2 流合成新文件，`u` 使用 fileName + `_new`。必须校验旧基线与新文件 MD5；当前模块不执行未验证补丁。
4. **纠正旧记录：** `RecoverySystem.verifyPackage` 位于 `UpdateService.y`（约5156），只有 `RomUpdatePreromTask` 两个调用点（约113/291），用于预置资源包导入。`UpdateService.z` 实际是递归删除辅助，绝不是签名校验。不能因为 orescerts.zip 缺失就认定普通 RUS 网络 XML 不可下载。固件未检出的 orescerts.zip 也不可以用 otacerts.zip 代替。
5. ExSystem `m6/e$a.b` 收到 `ROM_UPDATE_CONFIG_LIST` 含目标名后，`m6/e.e0` → `n` 查询 `content://com.oplus.romupdate.provider.db/update_list` 的 version/xml → `V/T` 解析 → `Y` 写 `/data/oplus/os/config/sys_aifluid_config_list.xml` → 重载并通知 `o6/r.s1`。
6. 初始加载依次读 `/system_ext/etc/sys_aifluid_config_list.xml` 与 `/data/oplus/os/config/sys_aifluid_config_list.xml`；`m6/e.T`（约3591）用 XML **内部版本 >0 且不低于当前版本** 防回退。RUS 数据库元数据版本与 XML 内部版本是两层，没有发现原版要求两者数值相等；0.11.0 移除了待应用路径的错误等值要求。

模块保留 TLS、域名限制、zip/file MD5、解压上限、UTF-8、严格 XML 与版本/配置修订号检查。MD5 是完整性检查，不是独立的数字签名。0.11.0 新清单策略明确拒绝重复目标、非文本、未知类型、越界文件名及非法校验字段。

## 尚未完成 / 当前边界

`ColorOsRusRules` 和 provider 的 `canApplyVerifiedCloudRules=false` **仍保留**，原因改为：尚未获得目标 XML 全链路实测，不是误认普通网络包必须 OTA 证书。现在已证实请求/解密通，尚无取餐 XML 下载、应用、真实增量补丁的验收证据。

0.10.4 起已有名单+XML 查询独立结果、默认关闭的每日自选时间 JobScheduler 任务；非精确定时，允许省电延迟。0.11.0 状态分别报告打包等待、官方 no-new、无目标、增量不支持、目标完整包待实测，绝不将任意 200 当作取餐规则已更新。既有规则保留；不把服务端检查周期强制覆盖用户选择的时间。
