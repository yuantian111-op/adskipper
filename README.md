# 瞬跳 · AdSkipper

> 少一点等待，多一点轻松。纯本地离线的 Android 广告跳过助手。

[![Platform](https://img.shields.io/badge/Android-8.0%2B%20%28API%2026%2B%29-3DDC84?logo=android&logoColor=white)](#技术栈)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](#技术栈)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](#技术栈)
[![No Network](https://img.shields.io/badge/permissions-no%20INTERNET-E63E1C)](#权限与隐私)
[![Release](https://img.shields.io/badge/release-v1.0.1-E63E1C)](../../releases/latest)
[![Tests](https://img.shields.io/badge/tests-140%20passed-15803D)](#验证)
[![License](https://img.shields.io/badge/license-MIT-15803D)](LICENSE)

**瞬跳（AdSkipper）** 是一款纯本地离线运行的 Android 广告跳过助手。开启无障碍服务并选择需要保护的应用后，它会在开屏广告与弹窗出现时读取当前界面节点，依据内置规则与防误触保护识别「跳过 / 关闭」等按钮并自动点击。

- **不申请** `INTERNET` / `ACCESS_NETWORK_STATE`：无账号、无云同步、无统计 SDK，界面信息与日志仅在本机处理。
- **v1.0.1 稳定性加固**：移除会造成闪屏 / 卡顿的 `SplashShieldOverlay` 与危险坐标预击；废除无文案纯图标盲猜；弹窗消杀只在真实独立的浮层窗口生效；新增滑动静音窗、节点可见性 / 边界校验、防点进广告热区的祖先检查与同应用 4 秒防连点冷却。目标始终是 **宁可漏跳，绝不误点广告或乱点屏幕**。
- **v1.0.0** 完成全套前端「二次元化」重构：原创看板娘 **瞬酱（Shun）**、浅色 / 深色双主题、悬浮胶囊底栏与玻璃描边卡片；6 项 MOSS-Image 离线美术资产随包（约 196.4 KiB）。
- Release APK **3,008,758 字节（约 2.9 MiB）**，仅 `arm64-v8a`，Android 8.0+。

---

## 界面预览

截图取自 v1.0.0 真机（浅色 / 深色 × 首页 / 应用管理 / 规则库 / 系统通道体检）。v1.0.1 保留同一视觉风格，首页快捷设置已精简（移除遮罩与坐标入口），未另拍图版：

![AdSkipper 8 屏总览](docs/screenshots/final_ui_gallery.png)

| 首页 · 守护运行中 | 应用管理 | 规则库 | 系统通道体检 |
| --- | --- | --- | --- |
| ![light_home](docs/screenshots/light_home.png) | ![light_apps](docs/screenshots/light_apps.png) | ![light_rules](docs/screenshots/light_rules.png) | ![light_diag](docs/screenshots/light_diag.png) |

更多：[深色首页](docs/screenshots/dark_home.png) · [深色应用管理](docs/screenshots/dark_apps.png) · [深色规则库](docs/screenshots/dark_rules.png) · [深色诊断](docs/screenshots/dark_diag.png) · [6 项美术资产联系表](docs/screenshots/art_contact_sheet.png)

---

## 功能亮点

- **开屏广告自动跳过**：在选定应用启动时识别「跳过 / 跳过广告 / 点击跳过 / 关闭广告」及倒计时前缀 / 后缀、带空格的跳过文案、常见英文 Skip / Skip Ads 等并自动点击；开屏首段 25ms 冲刺扫描，另在 180ms / 450ms 做轻量补扫，尽量赶上延迟挂载的跳过按钮。
- **不再使用全屏遮罩**：v1.0.1 删除了 `SplashShieldOverlay` 及「无感开屏遮罩」设置。Android 无障碍事件与冷启动动画天然异步，硬盖遮罩会带来闪屏、卡顿与残留；现在不做任何遮挡或注入，只在实际节点出现时点击跳过。开屏广告仍可能短暂可见，这是「稳定 / 不误触优先」的取舍。
- **不做坐标盲点**：删除坐标记忆预击与不可见节点降级手势的路径；无障碍点击失败就放弃本次操作，不会把手指戳到当前屏幕的广告大图上。
- **应用内弹窗与悬浮挂件消杀**：自动关闭插屏 / 营销弹窗与悬浮关闭按钮，提供「标准」与「强力」两档；v1.0.1 只在真实独立的模态 / 浮层窗口启用（顶层窗口小于 88%×78% 或存在不同 layer 的双可见同包窗口，且顶层节点 ≤ 48、无底栏 Tab 文案），并彻底废除了无文案纯图标盲猜通道。
- **防误触**：标准档移除容易误伤的「取消 / 跳过 / 我知道了」与泛化信息流词（去看看 / 优惠券 / 开会员 / 广告 / 免费领 等）；上溯点击祖先时，若子树含「查看详情 / 点击跳转 / 点击下载 / 摇一摇 / 扭动 / 打开应用」等诱导词则拒绝点击；弹窗点击前校验节点可见性与边界，4 秒内同一应用不重复触发；列表滑动后 450ms 静音防点偏。
- **应用管理**：搜索应用名 / 包名；全部 / 已启用 / 推荐应用筛选；一键启用推荐、启用筛选结果、全部关闭；每应用独立策略与已跳过次数；桌面、输入法及敏感系统组件始终排除。
- **规则库**：内置 **186 条**规则（开屏文案、开屏 ViewId、弹窗规则、防误触），支持按类别筛选、逐条启停与自定义新增规则。
- **系统通道体检与诊断**：无障碍系统开关、真实 Binder 绑定态、电池优化白名单、后台保活指引；最近扫描采样日志默认折叠；一键复制脱敏诊断报告，便于排查漏跳。
- **跳过反馈**：可独立开关「跳过成功提示」与「轻震反馈」。
- **双主题二次元 UI**：浅色「清透天青 × 樱粉」/ 深色「夜幕星舰 × 霓虹薄荷」；看板娘状态 Hero 大卡会随服务状态切换（运行中 / 通道待连接 / 保护已暂停 / 等待选择应用）。

---

## 权限与隐私

| 项目 | 说明 |
| --- | --- |
| 网络权限 | **不申请** `INTERNET`、`ACCESS_NETWORK_STATE`（`AndroidManifest.xml` 中以 `tools:node="remove"` 强制移除） |
| 无障碍服务 | 核心能力，需用户在系统「无障碍」中手动开启；只读取当前窗口节点文本 / ViewId / 边界以识别并点击广告跳过控件，界面信息仅在本机处理、不上传 |
| `QUERY_ALL_PACKAGES` | 用于在本机列出已安装应用，供用户选择需要保护的 App；不联网上传 |
| `VIBRATE` | 可选的跳过成功轻震反馈 |
| 数据 | Room（规则、应用策略、统计、诊断日志）与 DataStore（偏好、主题）全部保存在本机；无账号、无云同步、无统计 SDK |
| 截屏 / 录屏 / 键盘记录 | **不涉及**；不申请重力、传感器等无关权限 |

> 无障碍权限是 Android 的强权限：开启前请确认只对可信应用授权。瞬跳只在本机按规则识别并点击广告跳过 / 关闭按钮，不会替你付款、登录、授权或删除内容。

---

## 技术栈

- **语言**：Kotlin 2.0.21
- **UI**：Jetpack Compose（BOM 2024.12.01）+ Material 3；XML Material 3 DayNight 主题资源
- **架构**：单 Activity + Jetpack Compose + ViewModel + Repository；核心匹配 / 防误触 / 弹窗策略引擎为无 Android 依赖的纯 Kotlin（便于 JVM 单测）
- **本地存储**：Room 2.6.1（KSP，导出 schema 至 `app/schemas`）、DataStore Preferences 1.1.1
- **系统能力**：AccessibilityService（节点提取与点击）、`PowerManager` 电池白名单检测；不绘制任何系统级遮罩
- **构建**：Gradle 8.11.1、Android Gradle Plugin 8.7.3、KSP、`compileSdk 35` / `targetSdk 35` / `minSdk 26`、JVM target 17、JDK 21 toolchain
- **包名 / 版本**：`com.adskipper.app` · `versionName 1.0.1` / `versionCode 2`
- **测试**：JUnit 4 + coroutines-test；4 个测试类、**140 项 JVM 单元测试**

### 工程结构

```text
app/src/main/java/com/adskipper/app/
├─ AdSkipperApp.kt / MainActivity.kt     应用入口、主框架与悬浮胶囊导航
├─ accessibility/                      无障碍服务（AdSkipAccessibilityService）、
│                                        节点提取与浮层判定（AccessibilityNodeExtractor）、
│                                        诊断日志（DiagnosticsHub）
├─ engine/                             纯 Kotlin 规则与策略引擎：
│                                        AdSkipMatcherEngine（匹配 / 防误触打分）、
│                                        DefaultSkipRules（186 条内置规则）、
│                                        PopupAdExterminatorEngine（弹窗消杀 / 冷却）、
│                                        SplashSessionTracker / SplashShieldPolicy（开屏会话与安全策略）
├─ data/                               Room DB / DAO / 实体、DataStore 偏好、
│                                        AdSkipRepository、InstalledAppsRepository
├─ ui/
│  ├─ theme/                            浅色 / 深色双主题（Theme.kt）
│  ├─ components/                       AnimeGlassCard / AnimeStatusPill / MascotSpeechBubble
│  ├─ home/                             首页：看板娘 Hero、战绩卡、快捷设置、最近记录
│  ├─ apps/                             应用管理：筛选、批量操作、逐应用策略弹窗
│  ├─ rules/                            规则库：分类筛选、规则卡、新增规则弹窗
│  └─ diagnostics/                      诊断与保活：状态体检、日志折叠、复制脱敏报告
├─ app/src/main/res/drawable-nodpi/    6 项离线 WebP 美术资产（anime_*.webp、ic_launcher_anime.webp）
├─ app/src/test/                        4 个测试类（140 项）：
│                                        AdSkipMatcherEngineTest / PopupAdExterminatorEngineTest /
│                                        SplashSessionTrackerTest / SplashShieldPolicyTest
├─ app/schemas/                         Room 导出 schema（v1 / v2 / v3）
├─ docs/screenshots/                    8 张 v1.0.0 真机截图 + 总览 + 美术资产联系表
├─ CHANGELOG.md                         更新日志
└─ docs/releases/                       各版本发布说明（v1.0.0 / v1.0.1）
```

### 工作流程

1. **开屏阶段**：目标应用启动 → `SplashSessionTracker` 开启会话 → `AdSkipAccessibilityService` 以 25ms 间隔扫描节点（并在 180ms / 450ms 补扫）→ `AdSkipMatcherEngine` 按开屏文案 / 倒计时 / ViewId 匹配并做防误触评分 → 自动点击「跳过 / 关闭」。不绘制遮罩，不做坐标盲点。
2. **弹窗阶段**：`PopupAdExterminatorEngine` 仅在真实独立浮层窗口内识别明确的关闭控件，按标准或强力策略自动关闭；命中敏感语义、广告诱导热区或不可见节点时放弃点击，点击失败不降级手指戳屏。
3. **学习与展示**：跳过次数、节省时间、最近记录写入本地 Room；首页与看板娘气泡实时更新；规则库可启停规则或新增自定义规则。
4. **诊断与保活**：诊断页检查无障碍系统开关与真实 Binder 绑定态、电池优化白名单与后台管理，并允许一键复制脱敏报告；遇到系统策略限制时给出目标厂商的保活设置入口。

---

## 二次元 UI 设计

v1.0.0 以 **「Clean Cel-Shaded Anime × Light Cyber Utility」** 重构全部界面；v1.0.1 保留视觉体系，只精简设置项：

- **原创看板娘「瞬酱（Shun）」**：银白短发 + 薄荷青发尾 + 青色闪电发卡 + 琥珀金瞳 + 透明青框赛博护目镜；6 项 MOSS-Image 资产在构建期离线生成并转为 WebP（合计 201,072 字节 / 196.4 KiB）。
- **浅色主题**：`#F4F8FB` 冰川淡青白底 / `#FFFFFF` 主卡 / `#0099A8` 澄澈青碧主色 / `#5A6FE6` 星辉蓝紫 / `#F06292` 樱粉点缀。
- **深色主题**：`#0E1420` 深靛蓝夜空 / `#161F30` 主卡 / `#4CE6D8` 霓虹薄荷青 / `#97A8FF` / `#FF8AB3`。
- **组件**：`AnimeGlassCard`（1dp 淡描边 + 渐变高光）、`AnimeStatusPill`（运行中 / 已拦截 / 开屏 / 弹窗 / 推荐）、`MascotSpeechBubble`（看板娘头像 + 实时状态短句）、悬浮胶囊底部导航（缩放 / 弹跳选中态）。

| 资产 | 文件（drawable-nodpi） | 用途 |
| --- | --- | --- |
| 主锚图 | `anime_hero_active.webp` | 首页「守护运行中」右侧看板娘 Hero |
| 待机图 | `anime_hero_idle.webp` | 未开启 / 待连接 / 暂停 Hero |
| 头像 | `anime_avatar_mascot.webp` | 看板娘气泡头像 |
| Chibi 空状态 | `anime_empty_logs.webp` | 暂无跳过记录插画 |
| 诊断横幅 | `anime_diag_banner.webp` | 系统通道体检页顶部横幅 |
| 启动图标 | `ic_launcher_anime.webp` | 自适应桌面图标前景（青白底 + 闪电盾牌） |

---

## 下载与安装

- 从本仓库 [Releases](../../releases/latest) 下载：`AdSkipper-v1.0.1-release.apk`
- 支持：Android 8.0+（API 26+）；Release 仅 `arm64-v8a`，Debug 保留 `arm64-v8a + x86_64`
- 安装后在系统「无障碍」中开启 **瞬跳**；回到 App，在「应用」页勾选要保护的应用，首页「自动跳过」保持开启即可。

### 校验值（v1.0.1）

```text
文件: AdSkipper-v1.0.1-release.apk
大小: 3,008,758 字节（约 2.9 MiB）
SHA-256: 6f5dacb39fdd96bf5245e8fd1389a16679e3303ba55d92b2c99a2ae918920f4d
包名: com.adskipper.app   版本: 1.0.1 (versionCode 2)
架构: arm64-v8a（Release）
签名证书 SHA-256: 3e19934793de7ea8aca3842e2b4c89bb089e0e5accd42c4e0bf793803d527ad4
```

升级请直接覆盖安装（不要先卸载）：`com.adskipper.app` 与 v1.0.0 使用同一签名证书，原配置与记录保留。

---

## 从源码构建

### 环境要求

- JDK 21（`jvmToolchain(21)`；JVM target 17）
- Android SDK：`compileSdk 35`、Build-Tools 35
- Gradle 8.11.1（Wrapper 会自动下载或使用本机缓存）

```powershell
# 1. 在项目根目录创建 local.properties（不要提交）
#    sdk.dir=C\:\\Users\\<你的用户名>\\AppData\\Local\\Android\\Sdk

# 2. 设置 JAVA_HOME 后运行单元测试 + Debug / Release 构建
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
#    Release 产物：app\build\outputs\apk\release\app-release.apk（约 2.9 MiB，arm64-v8a）
```

Release 签名使用根目录的 `keystore.properties`（`.gitignore` 已忽略，**不要提交**）：

```properties
storeFile=release-keystore.jks
storePassword=<你的口令>
keyAlias=<你的别名>
keyPassword=<你的口令>
```

> 未提供 `keystore.properties` 时，Release 构建会回退为 debug 签名；要发布正式包请保留自己的签名 keystore。`gradle.properties` 未固定本机 JDK 路径，按环境设置 `JAVA_HOME` 即可。

---

## 验证

| 检查 | 结果 |
| --- | --- |
| JVM 单元测试 | 4 个测试类 **140 / 140 通过**（0 failures / 0 errors / 0 skipped） |
| Release 构建 | `assembleRelease` + `lintVitalRelease` 通过 |
| APK 体积 / ABI | 3,008,758 字节；仅 `arm64-v8a` |
| 权限 | 仅 `QUERY_ALL_PACKAGES`、`VIBRATE`；**0 个网络权限** |
| 美术资产 | 6 项 WebP 合计 201,072 字节（≤ 1.8 MB 预算） |
| 静态红线 | `!!` / `Thread.sleep` / `GlobalScope` / `with(Dispatchers.` 0 处；`engine/` 无 Android 依赖 |
| 真机验证（同来源防误触版本） | B 站冷启动 + 4 屏信息流滑动 / 返回 0 误触、0 误跳个人中心；大众点评信息流 2 屏滑动 0 误触、0 崩溃；防误触日志无新增「弹窗 · ×」误触记录 |

> 说明：真机验证基于同一套 v1.0.1 防误触代码的构建；v1.0.1 Release 重新升版打包并以单元测试 + 签名构建验收。单台设备的结果不代表所有厂商系统、所有 App 版本；开屏 / 弹窗 UI 结构变化时可能需要更新规则。

---

## 已知限制

- 依赖 Android 无障碍服务；部分厂商系统可能限制自启动 / 后台运行，需在系统设置中为瞬跳开启自启动、关闭电池优化或锁定后台。
- 广告页面的按钮文案 / ViewId 由第三方 App 决定，版本更新可能导致规则失效；可在「规则」页新增或调整自定义规则。
- **不提供「0ms 完全看不到开屏广告」的保证**：本版本移除了全屏遮罩与坐标盲点，广告仍可能短暂可见；跳过按钮延迟挂载时可能晚一跳或漏跳。这是避免误触、闪屏与反点广告的主动取舍。
- 为避免误触，部分判定较保守（例如复杂 / 非标准弹窗、无文案纯图标按钮会直接放弃）；若遇到漏跳，欢迎反馈具体应用与页面。
- 本项目仅供个人学习与自用，请遵守所使用 App 的用户协议与当地法律法规；与任何广告平台 / 应用开发者无关。

---

## 更新日志

完整记录见 [CHANGELOG.md](CHANGELOG.md)；各版本发布说明见 [docs/releases](docs/releases)。

### v1.0.1 — 2026-12-30

- **移除遮罩与坐标预击**：删除 `SplashShieldOverlay` 与坐标盲点代码，取消不可见节点降级手势；旧偏好中的遮罩 / 坐标字段强制关闭；首页快捷设置精简。
- **防误触彻底加固**：废除无文案纯图标盲猜通道；弹窗消杀仅对真实独立浮层窗口生效（顶层 < 88%×78% 或不同 layer 双窗口、节点 ≤ 48、无底栏 Tab 词）；移除标准档易误伤词；祖先点击排除广告跳转热区；滑动后 450ms 静音；同应用 4 秒防连点。
- **开屏补扫**：保留 25ms 冲刺、18ms 手势与 Fast-Path，新增 180ms / 450ms 轻量补扫。
- **质量**：4 个测试类 140 项 JVM 单测通过；Release 3,008,758 字节、`versionCode 2`、仅 `arm64-v8a`、零网络权限、与 v1.0.0 同签名。

### v1.0.0 — 2026-12-28

- **新增**：整套「瞬酱 Shun」二次元化前端重构（浅色 / 深色双主题、看板娘 Hero、玻璃卡片、气泡、悬浮胶囊底栏）；6 项 MOSS-Image WebP 资产；自适应启动图标切换。
- **核心**：无障碍开屏 / 弹窗广告跳过；标准 / 强力弹窗消杀与语义防误触；25ms 冲刺扫描；186 条内置规则 + 自定义规则；应用管理、批量操作与逐应用策略；诊断与保活；复制脱敏报告。
- **质量**：127 项 JVM 单测通过；Release 3,041,532 字节、arm64-v8a、零网络权限；真机四页浅 / 深色截图与无障碍绑定验收。
- 说明：v1.0.0 中的无感遮罩、坐标记忆与 v1.0.1 的防误触取舍详见 [docs/releases/v1.0.1.md](docs/releases/v1.0.1.md)。

---

## 许可证

[MIT](LICENSE) © 2026 AdSkipper contributors
