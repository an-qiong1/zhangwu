---
type: config
created: 2026-11-26
updated: 2026-11-26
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
└── ui/theme/                  # Color/ColorConstants/Theme/Type
```

- 新屏幕文件放 `com.example.zhangwu` 根包下，命名 `XxxScreen.kt`；数据类放 `model/`，持久化放 `database/`，状态放 `viewmodel/`。
- 报告、诊断、临时产物一律写到 `C:\我的仓库\工作空间\temp\zhangwu\`，**不进项目目录**。

## 4. UI / 交互设计语言（新增功能必须遵守）

这是本项目最需要保持一致的部分。新增任何界面或交互，先对照本节。

### 4.1 主题与颜色

- 统一包在 `ZhangwuTheme { }` 内，深浅色由 `ThemeViewModel` + 系统设置决定。
- **优先用 `MaterialTheme.colorScheme.*`**（dynamicColor 在 Android 12+ 默认开启，跟随系统壁纸取色）；不要在业务代码里写死 `Color(0xFF...)`。现存少量硬编码状态色是历史遗留，新代码别再增加。
- 语义约定：
  - `primary/onPrimary` — 主操作、选中态、FAB
  - `surface` — 卡片背景；`background` — 页面背景
  - `surfaceVariant/onSurfaceVariant` — 未选中按钮底、次要文字、占位图标
  - `tertiary` — 已购入/完成态；`error` — 删除等危险操作
- 状态色用 `ColorConstants.kt` / theme 里已有的定义，不要各页自定义。

### 4.2 形状与圆角

- 主题 `Shapes`：extraSmall 4dp / small 8dp / medium 16dp / large 20dp / extraLarge 24dp。
- 现状并存两种写法，新代码统一按场景选：
  - 主列表卡片、总览卡：`MaterialTheme.shapes.large`（20dp）
  - 表单页卡片、输入框、图片框：`RoundedCornerShape(12.dp)`
- 同一屏内圆角必须一致，不要 12dp/16dp/20dp 混用。

### 4.3 排版

- 用 `MaterialTheme.typography.*` 或 `Type.kt` 已有 scale；项目实际高频值：
  - 页面标题 **22sp / ExtraBold**（`CommonPageTitle`）
  - 卡片主标题 17sp SemiBold、价格 22sp Bold、次要信息 12~14sp
  - 表单标题 `titleMedium`，辅助说明 `bodySmall`（11~12sp）
- 中文文案一律简体中文；按钮文案短（"确定""取消""添加成功"）。

### 4.4 公共组件（**必须复用，不要重造**）

- `CommonPageTitle(title, showBackButton, showSearchIcon, horizontalPadding=16.dp, ...)`：
  - 22sp ExtraBold 标题、48dp 图标按钮、24dp 图标、12dp 垂直 padding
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
- 确认类操作用 `AlertDialog`（标题 + 内容 + 确定/取消），危险操作文案带 ⚠️ 提示。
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

- 资产 + 心愿单都做；入口为"粘贴文本（正则）"+"购物截图（ML Kit 中文离线 OCR）"两个 tab。
- 商品链接直接抓取**不做**（电商反爬/登录态，纯 app 内不可行）。
- 流程：解析 → **可编辑预览** →「填入表单」→ 用户确认保存。不做无人值守一键添加。
- 交互遵守第 4 节：入口放添加页顶部，用 `RoundedCornerShape(12.dp)` 卡片、primary 主按钮、中文短文案、Toast 反馈；OCR 跑后台线程。
- 截图直接落盘进 `filesDir/images/`（复用第 6 节方案），与手动选图同一套逻辑。
- 品类用关键词匹配现有分类，猜不中留"未分类"，不硬猜。

## 8. 已知技术债与诊断报告

所有诊断/方案在 `C:\我的仓库\工作空间\temp\zhangwu\`，动手前先读：

- `滑动掉帧诊断_20261126.md` + `问题清单_20261126.md`：掉帧 P0（图片 `.size()`、去双重阴影、ImageRequest 缓存）、P1/P2 零碎优化
- `心愿图片同步丢图诊断_20261126.md`：URI 临时授权导致丢图、恢复先清空再写回
- 状态：均为静态分析，**未改代码、未跑真机**。环境无设备、无 JDK/SDK；真机补测需先解决。

## 9. 数据库与迁移规范（已发现真实缺陷，必须遵守）

- `@Database(version=3, exportSchema=true)`，schema JSON 必须提交到 `app/schemas/`，改动 Entity 后必须同步导出。
- **每次改表结构必须写 Migration** 并加到 `.addMigrations(...)`；禁止只改 Entity 靠卸载重装掩盖。
- **Migration SQL 里禁止硬编码 emoji/非 ASCII**：`MIGRATION_2_3` 的 `icon TEXT NOT NULL DEFAULT '\uFFFD?'` 就是 `❤️` 经 GBK 环境写坏的实例（用户看到的是问号）。真要存 emoji，用 Unicode 转义或纯 ASCII 默认值，代码侧再填。
- 新迁移写完必须有升级路径测试（旧版 DB → 新版，数据不丢），别只测全新安装。

## 10. 安全与隐私（现状有缺陷，新代码别再犯）

- WebDAV 密码现**明文存 DataStore**（`WebDavConfig.kt:34/56` `stringPreferencesKey("password")`），属历史遗留。新代码涉及凭证一律不写明文日志、不进备份 JSON、不进报告；要改就整体迁移到加密存储，别半途加一个"加密了一半"的字段。
- 日志只打状态，不打数据内容：`Log.d` 不要输出资产名称、备注、图片 URI、账号密码。
- 权限最小化：`AndroidManifest.xml` 里的 `READ_EXTERNAL_STORAGE`/`WRITE_EXTERNAL_STORAGE`/`requestLegacyExternalStorage` 是历史遗留（目标 SDK 36 下已无效），新功能**不要再申请存储权限**——用 `ActivityResultContracts.GetContent()`/app 私有目录即可。
- 备份 zip 含图片，属用户隐私；导出到 Download 时文件名别暴露敏感字段。

## 11. 测试现状与要求

- 当前单测只有 `SmokeTest.kt` 的 `assertEquals(2, 1+1)`，**等于没有测试**。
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
