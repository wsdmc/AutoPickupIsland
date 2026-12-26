# 星巴克专用口令桥接

- 0.11.6 合成CoffeePickupActivity曾使用“取餐码/C318”，原PCR返回空；改成0527仍空。此前通用模拟入口能显示模型不等于满足星巴克原PCR输入语义。
- 未修改 OrderInfoProcessor.smali processStringStarbucks（4383）读取 Constants.STARBUCKS_KEYWORD_LIST 的“取单口令”，或“晒口令”邻域。verifyStarbucks（5328）用 `\d+\.[^\n]*` 校验整行。正常格式是数字、点号和口令文字，不是普通C308。
- 同一原APK合成审计：分行“取单口令/318.测试咖啡”和单行“取单口令:319.测试咖啡”分别返回完整口令，product=拿铁/status=uncompleted；旧C318示例为空。PCR套件增至94断言。
- 另发现真实桥接缺陷：VoiceAssistNativeIsland.safeCode仅允许[A-Z0-9]{3,10}，即使原PCR取得口令也会在发卡前拒绝。0.11.7改NativePickupCode：普通格式保持原行为；仅可信AICR事件且tag=starbucks可接受1–6数字、点号和有界汉字/字母/数字等可显示文字，最长32，不删标点、不提炼数字、不把其他品牌放宽。
- 官方原PCR接受范围更宽；本桥保留长度/字符安全边界，不能宣称任意原PCR字符串100%等价。特殊未覆盖字符会安全拒绝，后续需实样本再扩。
- 测试App0.3.5采用专用“取单口令”和数字递增保留后缀；Coffee/Tea可显式指定合成名称、号码用于本地/云对比。没有改商家解析器或商家页面。
- code29/SHA8168CE896BB0E92FE48A7736048C1DD2E2A133C2525B95D31BD756FE84936523已安装；boot196。

## 实机合成验收

- CoffeePickupActivity原生采集→原PCR→小爱原生通知成功显示320.测试咖啡；本地product=拿铁，原云随后回填小黄油拿铁。通知id1863589920，instance7cfbc610-5d69-42a9-ac91-00b679eada11，代码与实例未变化，cloudName及EXTRA_TEXT为小黄油拿铁。
- 通知面板UI实际读到完整口令、名称、确认取餐。点击卡片精确返回CoffeePickupActivity，页面显示“已由超级岛/通知精确返回本页”。
- 只确认该合成320卡，active notification归零；重新进入同页，voice/dedup明确为当日已取餐拦截；测试页切新码309.测试咖啡后成功发布并云回填。
- 测试细节：shell --activity-reorder-to-front重入时没有携带原自定义fixture_code，现有测试页getIntent被替换；因此下一码取默认308+1=309，不是320+1。不是生产解析器改码；不要用此case声称测了321或真实商家改码。
- 全部13隔离套件（PCR94）、95JVM边界、43装载边界及34Android通知对象/实际模板inflate通过。真实星巴克下单/小程序DOM及网络迟到与确认恰好并发未实测；后者目前为策略测试与代码保护，不夸大为现场竞态验收。
- 经UI应用关闭cloud_text_name，读取prefs=false；原两图像设置仍true但无执行能力，与测试前一致。没有清除真实取餐记录，没有上传真实订单。
