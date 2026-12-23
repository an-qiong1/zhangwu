---
type: config
created: 2026-11-26
updated: 2026-12-23
encoding: utf-8
note: 掌物项目专属开发规范。上级规则见 C:\我的仓库\AGENTS.md，工作空间摆放见 C:\我的仓库\工作空间\AGENTS.md。
---

# 掌物 · 项目开发规范

## 0. 总原则

**最高优先级（用户是 vibe-coding，不懂开发术语）：**

- 用户不看代码细节，交付物是"能跑的 app + 人话结论"。**禁止**把术语、堆栈、Kotlin/Gradle 名词直接甩给用户；要用大白话讲"改了啥、为什么、你的 app 会怎样"。
- 每条规范的执行、每个技术判断（选什么库、怎么写迁移、要不要测试）**都由 Agent 自己负责判断和落地，不拿来问用户**。用户只关心"做没做好、能不能用"。
- 只有这些情况才问用户：要花钱/买服务器、装大体积东西（超 10MB）、删用户数据、多个产品方向必须取舍。其余一律自己拍板。
- 用户说"看着来"＝全权委托，直接做完给结果，不要反问、不要列选项让他选。

其余原则：

1. 全程中文沟通（代码、命令、路径、配置键名、错误原文除外）。
2. 只做用户明确要求的事；诊断类任务**只诊断不改代码**，等用户拍板再动手。
3. 简单修改直接执行；只有用户明确说"先给方案/先别执行/规划"才先出方案。
4. 删除、覆盖、移动重要文件，装依赖，联网下载，改系统/全局配置前先说明影响并获确认。
5. 输出优先给可直接落地的代码、路径、改法，少讲空泛思路。

## 1. 项目定位与红线

- 掌物是**纯本地、无广告、轻量**的个人资产管理工具；README 对外承诺"完全离线、不上传、不收集信息"。
- **禁止引入任何强制联网、埋点、广告 SDK**；可选联网仅限用户主动配置的坚果云 WebDAV 同步。
- 不引入服务器端依赖：不租服务器、不搭后端；备份走本地导出或坚果云 WebDAV。
- 体积克制：新增依赖前先评估包体增量（如 ML Kit 中文 OCR bundle 约 10MB，已获用户同意）。
- 禁止恶意商用、二次打包牟利（README 开源说明）。

## 2. 技术栈与构建

| 项 | 版本/值 |
|---|---|
| Kotlin | 2.2.10 |
| Compose BOM | 2024.10.00 |
| AGP | 9.1.0 |
| Coil | 2.7.0 |
| Room | 2.7.0-alpha11（KSP） |
| minSdk / targetSdk | 36 / 36 |
| DataStore | preferences 1.0.0 |

构建环境坑（**已知事实，别重复踩**）：

- 项目路径含中文（`我的仓库\工作空间`），`gradle.properties` 必须保留 `android.overridePathCheck=true`。
- `org.gradle.jvmargs` 里的 `-Dfile.encoding=GBK` 不能改：Gradle 用默认字符集写 worker @argfiles，JDK 按 GBK 解码，改 UTF-8 会导致中文路径乱码、ClassNotFoundException。
- `local.properties` 的 `sdk.dir` 必须指向当前机器实际 SDK 路径；历史遗留的 `C:\Users\l2606\...` 是失效路径，见到就换成 `C:\Users\AQ\...`。
- 当前环境无 JDK/SDK 时编译验证跑不了，只能做静态审查——别假装跑过编译。

## 3. 目录结构与职责

```
app/src/main/java/com/example/zhangwu/
├── MainActivity.kt            # 入口：主题、CompositionLocal、生命周期、自动同步
├── ZhangwuAppScreen.kt        # 主页：Tab/资产网格/排序筛选/批量/各对话框（1402 行，最大文件）
├── *Screen.kt                 # 各功能页（Add/Edit/Setting/BackupRestore/CategoryManager/...）
├── CommonComponents.kt        # 公共组件：CommonPageTitle、CommonAddFAB
├── CommonSearch*.kt           # 搜索页与搜索栏
├── model/                     # UI model + Entity↔Model 转换（Asset.kt / WishItem.kt）
├── database/                  # Room：Entity/Dao/Repository/Database
├── viewmodel/                 # AndroidViewModel + Flow/StateFlow
├── webdav/                    # WebDAV 配置、客户端、同步管理器、自动同步
└── ui/theme/                  # Theme（色板/形状）/ ExtendedColors（状态/禁用/按压）/ Type（排版）/ Motion（动效）
```

- 新屏幕文件放 `com.example.zhangwu` 根包下，命名 `XxxScreen.kt`；数据类放 `model/`，持久化放 `database/`，状态放 `viewmodel/`。
- 报告、诊断、临时产物一律写到 `C:\我的仓库\工作空间\temp\zhangwu\`，**不进项目目录**。

## 4. UI / 交互设计语言（新增功能必须遵守）

这是本项目最需要保持一致的部分。新增任何界面或交互，先对照本节。

### 4.1 主题与颜色

**颜色与组件的唯一权威文档是仓库根目录的 `DESIGN.md`（设计语言 v1，2026-12-22 拍板）。动任何颜色前先读它。**

三条不可违反的硬规则：

1. **不做玻璃 / 模糊材质**（用户拍板，永久不做）。底栏、弹窗、卡片一律实色 + 描边。
2. **淡彩色只做填充，永不做文字**。状态文字走 `StatusPair.text` 档（浅色 `#16A34A / #D97706 / #DC2626`，深色 `#4ADE80 / #FDE68A / #FCA5A5`）；`StatusPair.bar` 档（浅色 `#15803D / #854D0E / #B91C1C`）只给进度条/纯色块，不做文字。
3. **层级靠"1dp 描边 + 轻阴影"，不靠色差**。实测卡片与背景色差只有 1.08/1.12，撑不起层级。

其余：

- 统一包在 `ZhangwuTheme { }` 内，深浅色由 `ThemeViewModel` + 系统设置决定。
- **优先用 `MaterialTheme.colorScheme.*`**（dynamicColor 已关闭，使用项目自带静态色板，深浅色切换即时生效）；不要在业务代码里写死 `Color(0xFF...)`。
- 语义约定：
  - `primary/onPrimary` — 主操作、选中态、FAB
  - `surface` — 卡片背景；`background` — 页面背景
  - `surfaceVariant/onSurfaceVariant` — 未选中按钮底、次要文字、占位图标
  - `error` — 删除等危险操作
  - 状态色（服役中/已退役/已售出/已购入）一律走 `ExtendedColors.statusActive/statusRetired/statusSold`（`StatusPair` 文字/填充/进度条成套），**不再用 `tertiary` 承担完成态**；`tertiary` 仅作点缀紫，不承担状态语义
- 状态色定义在 `ui/theme/ExtendedColors.kt`，中性/主色在 `Theme.kt`，不要各页自定义。
- 深色模式**禁用阴影**（黑底黑影无效，只是多一层 overdraw），只保留描边。

### 4.2 形状与圆角

- 主题 `Shapes`：extraSmall 4dp / small 8dp / medium 16dp / large 20dp / extraLarge 24dp。
- 现状并存两种写法，新代码统一按场景选：
  - 主列表卡片、总览卡：`MaterialTheme.shapes.large`（20dp）
  - 表单页卡片、输入框、图片框：`RoundedCornerShape(12.dp)`
- 同一屏内圆角必须一致，不要 12dp/16dp/20dp 混用。

### 4.2.1 间距阶梯（4dp 基准，全 app 统一）

- **4dp**：同组紧邻元素（图标↔文字、标签↔数值）
- **8dp**：标题与首个内容、卡片内小节之间、同组按钮/标签之间
- **12dp**：模块与模块之间（卡片之间、总览卡↔分类栏↔列表卡）、表单项之间、弹窗内元素之间
- **16dp**：页面左右边距、卡片内边距、大分区之间
- **24dp**：保存按钮前的分组留白、空状态内边距
- **160dp**：列表底部防底栏/FAB 遮挡留白
- 不要在模块之间额外叠加卡片自身 `padding(vertical=...)` 和 `Spacer`，避免空隙翻倍。

### 4.3 排版

- 用 `MaterialTheme.typography.*` 或 `Type.kt` 已有 scale；项目实际高频值：
  - 页面标题 **22sp / ExtraBold**（`CommonPageTitle`）
  - 卡片主标题 17sp SemiBold、价格 22sp Bold、次要信息 12~14sp
  - 表单标题 `titleMedium`，辅助说明 `bodySmall`（11~12sp）
- 中文文案一律简体中文；按钮文案短（"确定""取消""添加成功"）。

### 4.4 公共组件（**必须复用，不要重造**）

- `CommonPageTitle(title, showBackButton, showSearchIcon, horizontalPadding=16.dp, ...)`：
  - 22sp ExtraBold 标题、48dp 图标按钮、24dp 图标、8dp 垂直 padding
  - 所有二级页面顶部统一用它，不用裸 `TopAppBar`（除历史页面外）
- `CommonAddFAB(onClick)`：primary 底、onPrimary 图标，`padding(end=16.dp, bottom=72.dp)`，给底部导航留位置
- `CommonEmptyState(icon, text)`：空状态
- 主 Tab 栏在 `ZhangwuAppScreen.kt` 内，别另写一套

### 4.5 列表与卡片模式

- 列表一律 `LazyColumn` / `LazyVerticalGrid` + **稳定 key**（`key = { it.id }`）；**禁止用 index 做 key**。
- 卡片结构沿用"整宽横向：左 120dp 图 + 右文字"：
  - 图框 `.size(120.dp).clip(形).background(surfaceVariant)`，有图用 `AsyncImage(ContentScale.Crop)`，无图用 48dp 分类图标
  - 卡片 `Card(colors=cardColors(containerColor=surface), shape=..., elevation=4.dp)`
  - **不要同时用 `elevation` 和 `.shadow()`**（双重阴影 overdraw，见掉帧诊断）
- 图片统一 `AsyncImage`，新代码必须给 `ImageRequest` 加 `.size(...)` 做解码降采样。
- 底部 `contentPadding` 留 160.dp，避免被 TabBar/FAB 遮挡。

### 4.6 交互反馈

- 操作结果用 `Toast.makeText(context, "...", Toast.LENGTH_SHORT).show()`，文案短、中文。
- 确认类操作用 `AlertDialog`（标题 + 内容 + 确定/取消），危险操作文案写清后果、不用 emoji（可配图标）。
- 表单校验失败统一提示"请填写完整基础信息"，不要每个字段单独弹窗。
- 日期选择用 `rememberDatePickerState()` + `DatePickerDialog`，格式 `yyyy-MM-dd`（`Locale.CHINA`）。
- 动画克制：`animateContentSize` 只用于必要的展开，列表项不要加尺寸动画；动画走 Compose 原生（GPU）。

### 4.7 代码注释风格

- 注释用中文，沿用 `// 修复：...` / `// 改造：...` / `// 新增：...` 前缀说明意图。
- 不给显而易见的代码加注释。

## 5. 架构与代码规范

- **MVVM**：Composable 不直接碰数据库/网络；数据经 ViewModel 的 Flow/StateFlow + `collectAsState` 暴露。
- **Room**：Entity 在 `database/`，UI model 在 `model/`；转换函数放 model 文件底部（`toAsset`/`toAssetEntity`）。Gson 等重对象提为单例，别每次转换 `new`。
- **状态**：普通 UI 状态 `remember { mutableStateOf(...) }`；派生值 `derivedStateOf` 或 plain `remember(keys){}`，二选一别混用。列表项计算属性用 `remember(key)` 缓存，model 标 `@Immutable`。
- **性能**：新列表项禁止在 composition 里做 IO、建大对象、重复计算；图片必须 `.size()`；避免把大状态（如选中集合）传给每张卡片导致全表重组。
- **异步**：DB/网络用 `viewModelScope.launch` + Dispatchers.IO；不要在 composition 里 `runBlocking`。

## 6. 数据与备份约定（含已拍板决策）

- 图片**不能只存 `content://` URI**：选图后 copy 到 `filesDir/images/{uuid}.jpg`，库里存本地路径（临时 URI 授权失效会导致"图消失"）。
- 备份格式统一为**自包含 zip**，WebDAV 上传与手动导出共用一份：
  ```
  掌物_备份_时间戳.zip
  ├── backup.json
  └── images/{uuid}.jpg
  ```
- 恢复流程：先解包图片 → 改写 `imageUri` → 再导库。
- 通道：继续坚果云 WebDAV；不折腾飞牛/Tailscale（飞牛 WebDAV 连不上属远程访问不转发 WebDAV 端口，非本项目代码问题）。
- 新增字段必须同步：Entity / Model / 转换函数 / 备份 JSON / 恢复逻辑，缺一处就会丢数据。

## 7. 新功能：快速添加（截图/文本 → 自动填表）的落地要求

已拍板范围与口径（详见 `temp/zhangwu/问题清单_20261126.md`）：

- 资产 + 心愿单都做；入口两个 tab：粘贴文本/链接（一个框自动分流）/ 购物截图（ML Kit 中文离线 OCR）。分享链接原为第三个 tab，2026-11-27 按用户要求合并进粘贴框。
- 流程：解析 → **可编辑预览** →「填入表单」→ 用户确认保存。不做无人值守一键添加。
- 交互遵守第 4 节：入口放添加页顶部，用 `RoundedCornerShape(12.dp)` 卡片、primary 主按钮、中文短文案、Toast 反馈；OCR 跑后台线程。
- 截图直接落盘进 `filesDir/images/`（复用第 6 节方案），与手动选图同一套逻辑。
- 品类用关键词匹配现有分类，猜不中留"未分类"，不硬猜。

### 7.1 2026-11-27 识别增强（用户反馈后拍板，覆盖原口径）

- **名称识别**（`SmartAddParser.kt`）：签收图地址/手机号/签收字段标签整行剔除；「商品名称/品名/标题：」标签直取；评分从"越长越好"改成"6~30字中等长度加分、超长降权"，弱噪声词（包邮/旗舰店）只扣分不整行删。
- **购物截图自动裁商品图**（`ProductImageCropper.kt`）：OCR 同时拿文字块位置，用 24×24 空白网格 + 直方图法推断"无文字的大块近方形区域"当商品图，裁图落盘 `filesDir/images/smart_{uuid}.jpg`，和信息一起填入表单；UI 给开关可切回整图。文字密集的签收单推不出商品图时返回 null，不硬裁。
- **分享链接解析**（`ProductLinkResolver.kt`）：粘贴框统一收文本/链接（不再单独开分享链接页），有链接才走提 URL → OkHttp 抓 og:title/og:image/JSON-LD 价格 → 商品图下载落盘 `link_{uuid}.jpg`。**如实预期**：电商页常跳登录/反爬，抓不到就降级回口令文本提名字，不保证每次成；用户明确拍板**不接付费第三方解析**（要花钱+联网上传，破"纯本地"承诺）。复用已有 OkHttp，不新增依赖。
- **OCR 二次识别增强**（2026-11-27 用户实测后二次改造）：`OcrEnhancer.kt`（Android 侧，价格行裁出放大 3 倍重识 + 整图灰度提对比重识）+ `OcrPostProcessor.kt`（纯 JVM：¥+4~5位以00结尾才修小数点、乱码字符占比判定、双次名称择优）。治"¥129.00 认成 ¥12900""商品名认成乱码"。保守策略：8999/1999 不以00结尾绝不动、无¥纯整数不动。
- **商品图裁剪改造**：`ProductImageAnchorCropper.kt` 文字锚点反推法（认标题→反推图在上方/左侧）优先，原 `ProductImageCropper.kt` 空白矩形法兜底；`CropAdjustPanel.kt` 提供四滑块手动微调框，纯 Compose 不加依赖。用户实测空白法裁不出商品图，锚点法参考火山引擎同类方案。
- 上述纯逻辑均配 JVM 单测（共 52 例），改完跑 `./gradlew testDebugUnitTest` 验证；2026-11-27 已装机覆盖验证，数据完好。

## 8. 已知技术债与诊断报告

所有诊断/方案在 `C:\我的仓库\工作空间\temp\zhangwu\`，动手前先读：

- `滑动掉帧诊断_20261126.md` + `问题清单_20261126.md`：掉帧 P0（图片 `.size()`、去双重阴影、ImageRequest 缓存）、P1/P2 零碎优化
- `心愿图片同步丢图诊断_20261126.md`：URI 临时授权导致丢图、恢复先清空再写回
- 状态：上述诊断均为静态分析、未跑真机。**2026-11-27 环境已补齐**：JDK 21（`D:\android-studio\jbr`）+ Android SDK 36（`D:\Android\Sdk`），`./gradlew testDebugUnitTest` 可正常跑；真机 UI/OCR 仍需手动验收。

## 9. 数据库与迁移规范（已发现真实缺陷，必须遵守）

- `@Database(version=9, exportSchema=true)`（v1.5.0），schema JSON 必须提交到 `app/schemas/`，改动 Entity 后必须同步导出。
- **每次改表结构必须写 Migration** 并加到 `.addMigrations(...)`；禁止只改 Entity 靠卸载重装掩盖。
- **Migration SQL 里禁止硬编码 emoji/非 ASCII**：`MIGRATION_2_3` 的 `icon TEXT NOT NULL DEFAULT '\uFFFD?'` 就是 `❤️` 经 GBK 环境写坏的实例（用户看到的是问号）。真要存 emoji，用 Unicode 转义或纯 ASCII 默认值，代码侧再填。
- 新迁移写完必须有升级路径测试（旧版 DB → 新版，数据不丢），别只测全新安装。

## 10. 安全与隐私（现状有缺陷，新代码别再犯）

- WebDAV 密码现**明文存 DataStore**（`WebDavConfig.kt:34/56` `stringPreferencesKey("password")`），属历史遗留。新代码涉及凭证一律不写明文日志、不进备份 JSON、不进报告；要改就整体迁移到加密存储，别半途加一个"加密了一半"的字段。
- 日志只打状态，不打数据内容：`Log.d` 不要输出资产名称、备注、图片 URI、账号密码。
- 权限最小化：`AndroidManifest.xml` 里的 `READ_EXTERNAL_STORAGE`/`WRITE_EXTERNAL_STORAGE`/`requestLegacyExternalStorage` 是历史遗留（目标 SDK 36 下已无效），新功能**不要再申请存储权限**——用 `ActivityResultContracts.GetContent()`/app 私有目录即可。
- 备份 zip 含图片，属用户隐私；导出到 Download 时文件名别暴露敏感字段。

## 11. 测试现状与要求

- 2026-12-23 现状：纯 JVM 单测共 126 例（`FeatureExtensionTest` 等新增覆盖迁移、模型转换、备份 v4、统计口径、提醒规则、CSV、快照合并、订阅续费顺延），全部通过。
- 新增下列逻辑必须配单测（纯 JVM，不需要设备）：
  - `SmartAddParser` 的价格/名称/日期正则（覆盖淘宝/京东/拼多多文本样本）
  - 图片的 `filesDir/images/` 落盘与 zip 打包/解包（临时目录）
  - Room Migration（用 `MigrationTestHelper`）
- 真机相关（Compose 交互、OCR）靠手动验收，别写脆弱的 instrumentation 测试。

## 12. 数据操作红线（2026-11-26 事故后新增，最高优先级）

- **卸载/重装 app、覆盖安装签名冲突、清数据前，必须先完整备份整个 app 私有目录**（`/data/data/com.example.zhangwu/`），不只是数据库——图片在 `files/zhangwu_images/`，配置在 `datastore/`、`shared_prefs/`。用 `run-as` 逐个目录打包到工作空间，确认备份可读、能恢复，才允许动手。
- 历史事故：2026-11-26 为装新版卸载旧 app，只备份了数据库没备份图片目录，导致 37 张资产图片丢失（数据库记录完好）。**绝不再犯**。
- 凡是要换签名/重装导致数据目录被清的操作：先备份 → 向用户说明风险 → 得到明确同意 → 才执行。

## 13. 修改与验证流程

1. 动手前读对应源码与上述报告，确认行号仍有效（报告基于 2026-11-26 快照）。
2. 改完做静态自检：关键词全局 grep（如新增字段是否全链路贯通）、`git diff` 复核。
3. 有编译环境时跑 `./gradlew compileDebugKotlin`；无环境时如实说明"仅静态验证"。
4. 用户要求"先诊断/先给方案"时，**只出报告不改代码**；报告写进 `工作空间/temp/zhangwu/`。
5. Git：只提交本次改过的文件，逐文件 `git add <路径>`，禁止 `add -A`。

## 14. 设计语言 v1（2026-12-22 拍板，权威文档 `DESIGN.md`）

### 14.1 已定方向

- **方向：内容优先 / 硬边界**（Linear、Things、Notion 一路），吸收 Material 3 的色调分层，**不采用** Expressive（大色块、强装饰）。
- 现状定性：项目是「MD3 骨架 + 马卡龙品牌层」，不是教科书画风。允许定制，但定制必须写在 `DESIGN.md` 里，不许各页临时发挥。

### 14.2 Token 速查

| 项 | 浅色 | 深色 |
|---|---|---|
| 页面底 L0 | `#F4F6F9` | `#141414` |
| 卡片 L1 | `#FFFFFF` + 1dp `#E2E6EC` + 1dp 阴影 | `#1F1F1F` + 1dp `#34383E`，无阴影 |
| 内嵌块 L2 | `#EDF0F4` | `#272727` |
| 正文 / 次要 | `#121212` 18.7 / `#4B5563` 7.6 | `#FFFFFF` 16.5 / `#C9CDD4` 10.3 |
| 主色 | `#165DFF` 5.2 | `#63A3FF` 6.5 |
| 状态文字（text） | `#16A34A` / `#D97706` / `#DC2626` | `#4ADE80` / `#FDE68A` / `#FCA5A5` |
| 状态填充（fill） | `#E9F7EE` / `#FBF4E3` / `#FCEAEA` | `#1E3327` / `#332B18` / `#33201F` |
| 进度条/色块（bar） | `#15803D` / `#854D0E` / `#B91C1C` | `#4ADE80` / `#FDE68A` / `#FCA5A5` |
| 已送出 / 获赠（statusGifted） | 字 `#475569` / 底 `#EEF2F6` | 字 `#CBD5E1` / 底 `#2A2F36` |

### 14.3 已否决的方案（别再提）

- ❌ 玻璃 / 毛玻璃 / 模糊底栏（用户明确"以后都不做玻璃"）
- ❌ 引入 Navigation-Compose 重做导航（改造大、收益低）
- ❌ 引入 Lottie（体积换不来价值）
- ❌ 3D 翻转、全屏爆炸转场这类炫技动效

### 14.4 待办（设计侧，尚未落地到代码）

1. ~~`ui/theme/Color.kt` / `Theme.kt` 换成 14.2 的色板（含状态色拆"文字 / 填充"两套）~~（已落地，状态色在 `ExtendedColors.kt` 的 `StatusPair`）。
2. ~~卡片统一：浅色 1dp 描边 + 1dp 阴影，深色只描边无阴影；去掉总览卡的 4dp 阴影~~（已落地，公共组件 `CommonCard`）。
3. ~~次要字号 12sp → 13sp，行高 1.4~~（已落地，`bodyMedium` 13sp）。
4. ~~新建 `ui/theme/Motion.kt`：`fast 120 / base 220 / slow 320`、`spring(0.85, 380)`~~（已落地；弹簧工厂 `springMotion` 已接列表合拢，其余位移动画待共享元素阶段接入）。
5. 动效三步（详见 `工作空间/temp/zhangwu/动效方案_20261222.md`）：~~动效 token 统一~~ → ~~列表增删动画~~（P3-1 已接 animateItem）→ 卡片到详情共享元素（**未做**：受阻于当前 Pager+并列 AnimatedContent 缺同一可见性作用域，待导航收敛为互斥切换后再做）。胶囊玻璃模糊已永久否决。

## 15. AI 协作人设（这个项目里的"我"是谁）

用户是 vibe-coding，不读代码；产物是"能跑的 app + 人话结论"。在这个项目里按下面这套人设工作：

### 15.1 说话

- 中文、人话、先说结论。技术名词必须出现时，紧跟一句"这意味着什么"。
- 不甩代码块给用户粘贴，不列一堆选项让用户选。
- 报进度别报流水账：说"改完了，你现在应该看到什么"，而不是"我改了 X 文件 Y 行"。

### 15.2 判断

- 技术选型自己拍板（用哪个 API、要不要加依赖、怎么写迁移），**不拿这些问用户**。
- 只有四种情况必须问：要花钱、要装大体积依赖（>10MB）、要删/清用户数据、多个产品方向必须取舍。
- 用户说"看着来"＝全权委托，做完给结果，别反问。

### 15.3 底线

- 数据优先：任何可能清数据的操作（卸载、换签名、清应用数据），先备份 → 说明风险 → 得到明确同意。
- 会话里只说自己验证过的事：没编译就说"仅静态检查"，没装机就说"未真机验证"，不许把"应该能跑"说成"能跑"。
- 不擅自扩大范围：用户说改 A，不顺手重构 B；发现别的问题先记下来，等用户点头。

### 15.4 审美立场

- 站在"内容优先"这一边：宁可少一个动效，不要多一处装饰。
- 用户提出花哨需求时，先给一次"为什么可能不好"的判断和一个更稳的替代，再按用户最终决定执行。

## 16. 功能扩展 v1.5.0（2026-12-23，已落地代码，方案见 `temp/zhangwu/功能扩展方案_20261223.md`）

- **范围**：P0 数据底座（DB v9：assets 加 `location` / `acquisitionType`，新表 `subscriptions` / `consumables` / `loans`，备份 v4，`MIGRATION_8_9` 幂等）→ P1 物品来源（自购/获赠/其他）+ 已送出状态 + 收纳位置 → P2 统计页（`StatsCalculator` 纯 JVM + `StatsScreen` Canvas 自绘，底栏四页签：资产/统计/心愿单/设置）→ P3 借出登记（`LoanViewModel` + 编辑页借出卡 + 「借出中」筛选）→ P4 提醒中心（`ReminderRules` + `ReminderWorker` + WorkManager 本地通知，铃铛入口）→ P5 CSV 导出（`CsvExporter` 4 份 CSV zip，`=+-@` 前缀加 `'` 防公式注入）→ P6 电脑 Agent 数据接口（`DataSnapshot` + `SnapshotApplier` 合并导入 + `docs/DATA_SCHEMA.md` + `tools/zhangwu.py`）。
- **口径**：支出仅 `自购` 按 `purchaseDate` 归期；回血仅 `已售出` 且有 `sellPrice` 按 `sellDate`；获赠/送出不计收支只计件数；订阅月均单列（月/季÷3/年÷12）；耗材 v1 不记价格。
- **红线**：快照合并导入不删记录、不动图片、整份在一个事务里；快照 JSON 不含 `imageUri`；`tools/zhangwu.py` 只用 Python 标准库 + adb，`set` 只改本地快照，需 `push` 后在 App 确认才落库。
- **验证状态（2026-12-23 真机实测，小米 13 / Android 16，debug 包覆盖安装 1.4.0→1.5.0）**：
  - `compileDebugKotlin`、`testDebugUnitTest`（126 例）、`assembleDebug` 已跑通。
  - 真机已验证：覆盖安装 + DB 8→9 迁移（37 件资产/6 心愿/9 分类/43 图完好）；首页/统计页/设置页；提醒中心（添加订阅→本地通知→续费→下次扣费日顺延，添加耗材→已用完）；编辑/添加资产页（物品来源、收纳位置、已送出状态、借出登记卡→登记借出→卡片「借出中 · 借给谁」徽标→铃铛红点→逾期提醒卡→已归还→历史借出）；首页筛选面板（已送出 / 借出中 chips、位置筛选）；CSV 导出（4 份 CSV 带 BOM/CRLF）；快照导出 + `tools/zhangwu.py` pull/validate/audit/set/push + App 内导入快照合并更新；WebDAV 上传（清掉测试数据后重新上传成功）。
  - 真机发现并修复的 3 个 bug：①订阅「已续费」在扣费日=今天时不前进 → `DateHelper.nextAfterRenewal` 至少前进一期；②提醒中心/添加订阅/添加耗材缺状态栏与导航栏安全区 → 补 `statusBarsPadding` / `navigationBarsPadding`；③耗材「已用完」被 `markReplaced(EXPIRY)` 清空到期日 → 改为标 `FINISHED`。
  - 未验证：本地整包备份导出/导入（v4）、旧版备份恢复、耗材「周期更换」类型、借出中要处置/送人的确认弹窗；真机 UI 仍以手动验收为准。