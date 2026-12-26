# 0.11.0 / code22 三合一测试包

状态：构建、Lint、离线测试与 APK 签名验证通过；本轮 ADB 无设备，**未安装、未验证 system_server 实际装载**。不是“百分百复刻已验收”。

## 安装与迁移

1. 覆盖安装主模块 APK，保留原模块设置和已取餐记录，不需要清应用数据。
2. 在 Vector/LSPosed 为主模块选择五个建议作用域：系统框架、澎湃 AI 引擎（com.xiaomi.aicr）、超级小爱、AI 通话、系统界面。系统框架在 CLI 数据中通常是 system/0；XML 建议作用域为 android。**不要勾选微信或 QQ。**
3. 已装过旧 `io.github.mio.fixtureloader` 的，先在 LSP 管理器停用旧 loader，避免两个重定向器并存。旧 collector-carrier 不再是依赖，可暂留作回退，不需要先卸载。
4. 重启一次手机，使 system_server 装载同一版主 APK。只重启超级小爱不能替代这一步。每次升级 APK 后，已加载路径与新安装路径不符时会保守停用读取适配，须重启。
5. 模块页查看 Hook 状态：系统装载安装、工厂重定向、目标进程可见性、原读取回执。安装成功或“工厂已重定向”不等于收到 DOM，应继续看读取结果。

本版不读取 `/data/system/mio-wechat-loader.enable` 或 fixture UID 开关；**不要再运行旧 `启用取餐码微信读取.sh`**。旧开关留在设备上也不参与本版判断。本版无需额外 carrier APK、`--force-queryable`、单独 loader 或 root 一键脚本。

## 三合一实现及隔离

- 主 APK 包含 SystemCollectorLoader、工厂兼容 Interceptor、原始 oplus-framework.jar；原 PCR 插件仍完整内置。reader JAR 与 XML 通过原固件 SHA256 校验，不改写原 DEX。
- PMS 只对同用户、允许源 UID 的 ContentCatcher flags=0 工厂查询重定向；同时补齐这些源进程对主 APK 的 ApplicationInfo 装载查询。源 UID 通过 PMS 实时核对，不绑定开发手机的 UID。
- 微信由系统工厂加载只读组件；**不是给微信勾 LSP 作用域，但也不是“完全没有进程内代码”或“保证零风控风险”**。读取仍有 AppBrand Activity、前台路由、请求 nonce/TTL 等边界；QQ/聊天页面没有新增采集入口。签名一致的合成测试应用单独受控放行。
- 每个 hook 异常隔离；启动完成后才响应装载，连续三次装载异常本次启动停用；安装部分失败撤销本次已装 hooks；Binder identity 用 finally 恢复。不在 PMS 回调中同步访问 provider。
- Hook 状态是事件驱动上报，不是存活轮询。页面抬手的两个有界变化信号仍是 OS4 适配，不谎称原 ColorOS 全链路。无常驻 OCR/截图循环，但事件处理、播放动画和用户定时云同步不可能物理上零耗电。
- 本轮未改通知 UI、动画、官方确认按钮或关闭记录语义，不扩大到其他焦点通知。

## 一加 13 固件默认策略与用户排除项

主 XML 与固件字节一致：版本 20260225，47 条 scan（38 微信、3 支付宝、6 原生应用），另保留 4 条独立合成规则。原生应用为瑞幸、喜茶、蜜雪、肯德基、麦当劳、星巴克。全部规则存在不等于所有容器已适配/实测。

| 功能 | 固件证据 | 本版处理 |
| --- | --- | --- |
| 本地 PCR / 已适配 DOM / 上岛动画 | 原组件与现有接线 | 默认启用，不依赖三指开关；保留手动路径 |
| 模块无障碍 | useAccessibility=false | 非必要的可选补充信号，不默认要求开启 |
| 远端图像与发卡 | use_remote_img=false、remote_img_send_card=false | 默认关闭 |
| 记忆小布 | useMemoryBreeno=true | 按用户要求排除，不导入其服务 |
| 云端文本 | use_remote_ai_plugin=true，PCR 原 CloudRequest/KMS 类 | 原客户端字节码已在包中，跨系统云调用及同卡更新尚未接通；不默认上传真实页面 |
| 帮看 pickupCode | XML use_observer=true；Gleaner assets/observe-config.json 两层 enabled=false、enable_v_1=false | 不启动后台帮看；它与订单状态有关，不应说成完全无关 |
| 帮看打车等 | Gleaner teamTalkTaxi | 与目标无关，不迁移 |
| 无码等待 | 原 XML 各规则 need_waiting_status | 按此前用户选择继续隐藏未知占位，不重新放出“棍母”卡 |

Gleaner observe-config.json 版本 2026032301：pickupCode 的执行时长1800000ms、周期60000ms是关闭项的参数，不代表服务已启用。后续云端能否覆盖它，未拿到原 ColorOS 设备运行配置，不推测为已开启。

原云文本路径：PCR `CloudRequest.processContent(byte[],String,String,String)` → `startCloudRequest` → `personal-inference-cn.allawntech.com/flash_memory/api/v2/alg`。multipart 的 alg_name=PICK_UP_CODE、phone_model、text 等经 KMSCryptUtil 加密；null 图像不传 file。KMS 原分支为 ServiceBasedKMS + REE，不因包内有 TEE/SGX 类就认定必须系统 TEE。服务器模型不能从 APK 解包得到。没有进行真实订单/页面上传测试。

## XML 云下发

详见 COLOROS_RUS_PROFILE.md。已修正 Android16 和官方 GUID 失败全零兜底，电脑端三次收到 200/SUCCEED 并成功解密；均没有取餐 XML，未下载其他配置。名单更新、XML 更新、PCR 插件更新是不同通道。

XML 应用保险仍关闭，不能说手动同步已获得最新版。每日自选时间任务仍可用但默认不开；用户启用后才按系统调度执行，允许省电延迟。

## 验证与剩余实机项目

- `:app:assembleDebug :app:lintDebug :collector-carrier:assembleDebug --offline` 成功；Lint 0 errors / 29 warnings（并非零警告）。
- `Run-IntegratedAudit.ps1`：31 项 UID/多用户/参数/安装身份/签名边界 + 实际 APK DEX/原始资产内容检查通过。
- `Run-RusTransportAudit.ps1`：40 项请求与响应/清单边界通过；不等于原 DEX 差分、目标 XML 应用验收。
- apksigner 验证 v2 签名有效，aapt 核对 0.11.0/code22。APK 43,782,075 bytes（约41.75 MiB），SHA256 `f1842f71a1b9aed0bdb5772d9dd29e656de694c3bedeceaedbd2065e7dd4e374`。
- 尚需手机：只装主 APK + 五作用域重启；合成 app 同签名装载；微信真实订单读到 DOM；卡片/确认/换码；聊天页不采集；解绑旧 loader 后仍正常；小米系统日志无循环崩溃；修正后的手机 RUS 查询。八组 Android 隔离套件本轮未重跑，不能沿用 code21 的结果充当 code22 验收。
