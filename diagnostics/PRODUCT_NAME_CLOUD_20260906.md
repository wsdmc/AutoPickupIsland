# 商品名称与图像/云文本分支核对

## 0.11.6 实机更新（以下旧结论为历史记录）

- 已安装 code28/SHA3C3A65EA76D0D7FF848BC8C63F4EDF013C7074EBCDB14F38809577F378B805D8，boot195。新增默认关闭、确认上传文字才保存的云文本商品名开关。两个旧图像开关仍无执行能力。
- CloudNameEnrichment 只对新自动卡片、原规则允许路径发一次请求；单请求、30秒限流，无队列/重试/闲时循环。保留本地先发卡，异步只更新商品名。
- ColorOsCloudTextClient 复用未修改 PCR APK 的 buildRequestBody/buildHeaderMap/buildRequestUrl、KMS 和 formatResult；HTTP 外层自建限流量/超时/禁止重定向，避免原 startCloudRequest 日志打印请求头。未调用图像接口。
- 完整 protobuf-java3.25.5 已加入模块，原版 KMS 不再依赖 /data/local/tmp 诊断补丁。synthetic-bounded-network 成功返回固定107/小黄油拿铁/uncompleted。
- 用户明确允许后临时打开开关，仅自建合成页测试。0528 本地结果拿铁，21:32:58.557装饰原生卡；21:32:59.907前 voice/cloud_name 已报告回填成功。实际通知 id1858162992、instance03801dbc-a6f0-4731-8071-7dd0da75bc50，cloudName/EXTRA_TEXT=小黄油拿铁，semanticCode=0528。用户也目视确认名称变化。不是实际商家端到端验收。
- 配置revision/开关/30秒窗口、订单身份/实例/号码、当前仍存在卡片均检查；只接受单号码完全一致、uncompleted、合法短名称。确认/cancel前取消任务；复制同id通知，仅改3个RemoteViews商品名和EXTRA_TEXT，ONLY_ALERT_ONCE，保留原PendingIntents。95项JVM策略/边界（含后续星巴克校验）、34项Android对象复制/Parcel/三模板实际inflate测试通过；34项不发通知、不发送按钮。
- 此实现并非整个官方云链：不从云创建无号码卡片，不处理云端新号码/温度/配料/状态，不实现图像OCR。KMS初始化自身可能延迟；HTTP有限时不代表所有OEM初始化都能即时中断。
- 后续0.11.7星巴克合成卡已验收通知精确跳转、官方确认移除/当日重读不复活及新码发布。云结果恰好与确认同时到达的现场竞态尚未实测。已通过UI关闭临时云开关并核对prefs=false，原图像设置未改。

## 小米固件依赖核对

- 主模块/内置采集器无读取当前机 `/odm`、`/vendor`、`app-features` 配置的路径；PCR/解析XML/模型来自模块assets，解压到宿主codeCache。ColorOS原PCR smali检索也未见上述配置路径。
- 云XML RUS使用从指定一加13固件提取的PJZ110版本/区域参数，GUID采用官方失败分支64个0；不读取小米IMEI/序列号。
- 原PCR云文本buildHeaderMap等会读Android Build.MODEL作请求信息；不等于依赖ColorOS vendor配置，也不能保证服务端永远不作机型筛选。
- 仍依赖目标OS4的小米内容采集框架、超级小爱、AICR、AI通话服务、SystemUI和LSPosed作用域。已测单台不等于所有小米/Redmi ROM已验收。

## 当前事实

- 以前实际DOM包含“小黄油拿铁”，原PCR返回“拿铁”；本轮采集器修复未改变商品名算法。合成草莓摇摇奶昔完整名称成功不能代替瑞幸此问题验收。
- PCR `OrderInfoProcessor.getProductName` (PCR_smali 2762) 从product_info词典做包含匹配，命中返回词典项；只有空候选才调用getProductNameByKeywords (2957)。processString (4362) 把该结果传到formatOutput的productName (504)。因此不是只输出图标ID，但可以是粒度较粗的名称。
- 本模块ColorOsRecognizer.fromBundle读productName，IslandPublisher.displayProduct直接显示；modelAsset另用名称选图。现阶段不能称严格还原官方云开启时的标题策略。

## 官方后续分支（本地smali/XML证据）

- 已验证RUS XML第31行原注释：使用云侧算法一般需要显示餐品名，端侧一般不用，应和show_meal_name联动；use_remote_ai_plugin=true与use_remote_img=false为两个开关。
- m6.e XML解析将use_remote_ai_plugin写入m6.h.v (j0)，i0→h.o0读取它。
- g6.f在远端开关为false时才将本地productName调用g6.g.N写入j字段 (f.smali 673–679)。不能直接将本地词典名称视作云开启后的完整展示结果。
- g6.l云结果解析读取productName (l.smali 908)，经k清理后调用g.N (944)，同时处理温度、配料、号码等。
- g6.g.l返回j；k6.e.d (smali 556–600) 根据名称非空、结果类型/show_meal_name选择把它写入流体云JSON appName，否则显示规则应用名。因此“可能另有正式名称输出”有依据，但“本地名称仅用于图标”说法过强。

## 模块开关现状

- MainActivity的两个用户开关是本地图像OCR、ColorOS远端图像识别；BridgeProvider.setFallbacks保存prefs。
- 全部生产Java检索：BridgeClient.localImageOcrEnabled/remoteImageRecognitionEnabled只有定义，无调用方；remoteTextEligible也是策略实现尚无日用调用。ColorOsRecognizer生产recognize执行local及可选ONNX，没有processCloud调用。
- 因此不能把“开关已保存”作为实际远端请求/名称回填已接通。云XML/名单同步已成功是另一条配置下载链。
- 未在本轮开启开关、上传真实页面/截图、获取私人凭据或实现未验证云回填。后续需独立接通并展示真实运行状态；不能让云响应串单或覆盖更近订单。

## 原客户端合成联网探针（20:14补充）

- 显式运行OriginalCloudTextProbe synthetic-network；唯一输入为代码内固定的合成瑞幸107/小黄油拿铁/合成测试门店，不读取屏幕或用户订单。
- 未修改的PCR CloudRequest.processContent及KMSCryptUtil在本机可运行。首次缺com.google.protobuf.GeneratedMessageV3，诊断classpath补入完整protobuf-java3.25.5后，KMS加密成功并收到code107/productName小黄油拿铁/stateuncompleted。
- 无机型伪装、未获取私人凭据、未改hidden_api_policy。完整protobuf诊断dex约1.97MB，仅/data/local/tmp，尚未加入主模块依赖。
- 这是固定合成文本的原客户端网络正例，不是日用云名称回填完成；主0.11.3/0.11.4仍未自动发送云文本。两个图像开关在UI禁用并标注尚未接通，不能把保存配置当成功识别。
