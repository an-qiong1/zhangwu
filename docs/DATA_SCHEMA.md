# 掌物 · 数据接口说明（给电脑端 Agent 用）

> 适用版本：v1.5.0（App 版本号），数据库 v9，快照 `schemaVersion = 1`。
> 原则：**纯本地**。没有常驻局域网 HTTP 服务，所有数据交换都走文件：App 导出 → 电脑脚本处理 → 回到 App「合并更新」。不改图片、不删数据。

## 1. 数据怎么流转

```
App「设置 → 备份与恢复 → 导出数据快照（给电脑 Agent）」
        │  用系统文件选择器保存到 下载/掌物备份/（或 下载/）zhangwu-snapshot.json
        ▼
电脑：tools/zhangwu.py pull            # 扫描 下载/掌物备份 与 下载 两处，取最新的 zhangwu-snapshot*.json 拉回本地
      tools/zhangwu.py validate         # 校验格式
      tools/zhangwu.py audit            # 体检：缺位置/缺年限/到期/逾期/重复……
      tools/zhangwu.py list --type assets
      tools/zhangwu.py set --id 3 --type assets --set location=书房抽屉 --set expectedYears=3
      tools/zhangwu.py set --add --type assets --set name=台灯 --set purchasePrice=199 --set category=家具
      tools/zhangwu.py push              # 同时推到手机 下载/zhangwu-snapshot.json 与 下载/掌物备份/zhangwu-snapshot.json
        ▼
App「备份与恢复 → 导入快照（合并更新）」→ 选文件（下载 里的那份）→ 看摘要「将更新 X 条 · 新增 Y 条 · 忽略 Z 条」→ 确认
```

- `--file` 指定电脑本地快照路径，`pull`/`set`/`push`/`validate`/`audit`/`list` 都生效；不传默认仓库目录下 `zhangwu-snapshot.json`。

- 手机连电脑并开启 USB 调试（`adb devices` 能看到设备）。脚本只调用 `adb` 和 Python 标准库。
- 导入是**合并更新**，整份计划在**单个数据库事务**里执行，失败整体回滚：
  - 快照里的 `id` 与本地已有记录相同 → **只更新快照里写了的字段**，没写的字段（或 `null`）保持本地原值；
  - `id` 为空或 `0` → **新增**（名称/借出人等必填字段为空则忽略）；
  - `id` 在本地不存在、或试图把名称改成空 → **忽略**（计入「忽略 Z 条」），不会用快照里的 id 强行插入；
  - **永远不删除**任何已有记录，**永远不动图片**；
  - `sellDate` / `expectedReturnDate` / `returnedDate` / `expireDate` / `lastActionDate` 写成空串 `""` 表示清空该字段，不写表示不改。
- 快照**不包含 `imageUri`**（图片只走 App 自己的 zip 备份/WebDAV）。

## 2. 快照 JSON 结构（`zhangwu-snapshot.json`）

```json
{
  "schemaVersion": 1,
  "appVersion": "1.5.0",
  "exportedAt": "2026-12-23T10:30:00+08:00",
  "assets": [ ... ],
  "categories": ["全部", "文娱数码"],
  "wishes": [ ... ],
  "subscriptions": [ ... ],
  "consumables": [ ... ],
  "loans": [ ... ]
}
```

- 日期一律 `YYYY-MM-DD`（本地时区自然日）；`exportedAt` 是 ISO-8601 带时区偏移。
- 枚举用**中文展示值**（方便人读和 Agent 改），解析时同时兼容英文 code。
- 导出时省略 `null` 字段；导入时缺字段 = 不改。

### 2.1 `assets[]` 资产

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | int | 本地稳定 id；导出必有；导入时 0/空 = 新增 |
| `name` | string | 名称（非空） |
| `category` | string | 分类，默认 `未分类` |
| `tags` | string[] | 标签 |
| `status` | string | `服役中` / `已退役` / `已售出` / `已送出` |
| `acquisitionType` | string | `自购` / `获赠` / `其他` |
| `purchasePrice` | number | 自购=购入价；获赠/其他=估值（选填，0 表示没填） |
| `purchaseDate` | date | 购入/获得日期 |
| `expectedYears` | int | 预期使用年限，0 = 未设置 |
| `sellDate` | date | 处置日期（售出/送出/退役），可空 |
| `sellPrice` | number | 仅「已售出」有值 |
| `location` | string | 收纳位置（空串 = 未填） |
| `includeInSummary` | boolean | 是否参与资产总览金额统计 |
| `remark` | string | 备注 |

### 2.2 `wishes[]` 心愿单

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | int | 0 = 新增 |
| `name` | string | 名称 |
| `price` | number | 目标价格 |
| `targetDate` | string | 目标日期（`YYYY-MM-DD` 或空串） |
| `isPurchased` | boolean | 是否已购买 |
| `icon` | string | 图标（emoji，默认 `❤️`） |
| `remark` | string | 备注 |

### 2.3 `subscriptions[]` 付费订阅

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | int | 0 = 新增 |
| `name` | string | 订阅名称 |
| `amount` | number | 每期金额 |
| `cycle` | string | `每月` / `每季` / `每年`（折合月均 = amount ÷ 1/3/12） |
| `nextDueDate` | date | 下次扣费日；App 打开时会把过期日期按周期滚到未来 |
| `autoRenew` | boolean | 自动续费 |
| `remindDaysBefore` | int | 提前几天提醒，默认 3 |
| `category` | string | 分类 |
| `note` | string | 备注 |
| `isActive` | boolean | 启用中；停用后不提醒、不计月均 |

### 2.4 `consumables[]` 耗材

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | int | 0 = 新增 |
| `name` | string | 名称 |
| `kind` | string | `保质期到期`（用 `expireDate`）/ `周期更换`（用 `cycleDays` + `lastActionDate`） |
| `expireDate` | date | 仅保质期到期：到期日 |
| `cycleDays` | int | 仅周期更换：每多少天换一次 |
| `lastActionDate` | date | 仅周期更换：上次更换/开封日期 |
| `remindDaysBefore` | int | 提前几天提醒，默认 3 |
| `note` | string | 备注 |
| `status` | string | `使用中` / `已用完` / `已丢弃` |

下次到期日（派生，不存库）：`保质期到期` = `expireDate`；`周期更换` = `lastActionDate + cycleDays 天`。

### 2.5 `loans[]` 借出记录

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | int | 0 = 新增 |
| `assetId` | int | 借出的资产 id（新增必填且 > 0） |
| `borrower` | string | 借给谁 |
| `lendDate` | date | 借出日期 |
| `expectedReturnDate` | date | 预计归还日期，可空；过期未还进提醒中心 |
| `returnedDate` | date | 实际归还日期；空/不写 = 借出中 |
| `note` | string | 备注 |

一件资产可以有多条历史借出记录，同一时间只应有一条未归还。

## 3. App 本地数据库（Room v9）

表：`assets`（新增 `location TEXT NOT NULL DEFAULT ''`、`acquisitionType TEXT NOT NULL DEFAULT 'purchased'`）、`wishes`、`categories`、`subscriptions`、`consumables`、`loans`。迁移 `MIGRATION_8_9` 幂等，升级不丢数据；schema 见 `app/schemas/com.example.zhangwu.database.AppDatabase/9.json`。

备份 zip（本地 / WebDAV 共用）升级为 `BackupData.version = 4`，新增 `subscriptions` / `consumables` / `loans` 三个列表；旧版备份（v1–v3）仍可解码，缺的新字段按空列表/默认值补齐。

## 4. 统计口径（与 App 统计页一致）

- **支出**：仅 `acquisitionType == 自购`，按 `purchaseDate` 归到当月/当年求和。
- **回血**：仅 `status == 已售出` 且 `sellPrice` 非空，按 `sellDate` 归期。
- **净支出** = 支出 − 回血。
- **获赠 / 送出**：不计收支，只统计件数（获赠按 `purchaseDate` 归期，送出按 `sellDate` 归期）；获赠资产估值只计入首页资产总览。
- **订阅**：活跃订阅折合月均单列（月=金额，季=÷3，年=÷12），不混入资产支出。
- 耗材 v1 不记价格，不进统计。

## 5. `tools/zhangwu.py` 命令

仅依赖 Python 3 标准库 + 系统 `adb`。默认文件 `./zhangwu-snapshot.json`，可用 `--file` 指定。

| 命令 | 作用 |
|---|---|
| `pull [--output FILE]` | 扫描手机 `下载/掌物备份/` 与 `下载/` 两处，取最新 `zhangwu-snapshot*.json` 拉取到电脑（默认覆盖 `--file` 指定的本地文件） |
| `push [--input FILE]` | 校验通过后把快照同时推到手机 `下载/zhangwu-snapshot.json` 和 `下载/掌物备份/zhangwu-snapshot.json`（之后在 App 里点「导入快照」确认） |
| `validate` | 校验 schemaVersion、枚举、日期、数值、id 重复；有错退出码 1 |
| `audit` | 体检并输出建议：缺收纳位置、缺年限、价格为 0、默认分类、订阅/耗材已到期、借出逾期、重名 |
| `list --type TYPE [--filter 关键词]` | 列出一个类型的记录（assets / wishes / subscriptions / consumables / loans） |
| `set --id N --type TYPE --set field=value [--set ...] [--output FILE]` | 修改已有记录（或 `--add` 新增，id 自动写 0）；按字段类型转换布尔/数字/列表 |
| `ensure-category NAME` | 把新分类加进 `categories`（列表去重） |

示例：

```bash
python tools/zhangwu.py pull
python tools/zhangwu.py audit
python tools/zhangwu.py set --id 5 --type assets --set location="主卧衣柜第2层" --set expectedYears=3
python tools/zhangwu.py set --add --type consumables --set name="洗面奶" --set kind="保质期到期" --set expireDate=2027-03-01
python tools/zhangwu.py push
```

`set` 只改快照文件，不会直接改手机数据；必须 `push` 后在 App 里确认「合并更新」才落库。