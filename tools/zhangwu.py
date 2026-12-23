#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
掌物 · 电脑端 Agent 数据工具（只依赖 Python 3 标准库 + 系统 adb）

数据流转（2026-12-23 起全无界面，App 页面不保留导出/导入按钮）：
  pull      → adb 广播让 App 把最新数据导出到自己的外部文件目录 → adb pull 拉回电脑
  validate/audit/list/set → 只改电脑上的快照文件
  push      → adb push 到 App 外部文件目录 → adb 广播让 App 按合并计划落库（只更新/新增，不删任何记录、不动图片）

注意：set 只改电脑上的快照文件，不会直接改手机数据库；导入时只更新/新增，不删任何记录、不动图片。
详细字段说明见 docs/DATA_SCHEMA.md。
"""
import argparse
import copy
import json
import os
import subprocess
import sys
import time
from datetime import date, datetime, timedelta

DEFAULT_FILE = "zhangwu-snapshot.json"
# 2026-12-23：App 无界面接口，只读写 App 自己的外部文件目录（adb shell 可访问，普通 App 访问不到）
APP_PKG = "com.example.zhangwu"
APP_EXT_DIR = "/sdcard/Android/data/%s/files" % APP_PKG
REMOTE_FILE = APP_EXT_DIR + "/zhangwu-snapshot.json"
REMOTE_IN_FILE = APP_EXT_DIR + "/zhangwu-snapshot-in.json"
ACTION_EXPORT = "com.example.zhangwu.ACTION_EXPORT_SNAPSHOT"
ACTION_APPLY = "com.example.zhangwu.ACTION_APPLY_SNAPSHOT"
RECEIVER = APP_PKG + "/.SnapshotCommandReceiver"
# 兼容旧版：以前手动导出的快照可能停在公共下载目录，pull 找不到新版导出时回退扫描
LEGACY_DIRS = ["/sdcard/Download/掌物备份", "/sdcard/Download"]
SCHEMA_VERSION = 1
TYPES = ["assets", "wishes", "subscriptions", "consumables", "loans"]

ENUMS = {
    "assets": {
        "status": ["服役中", "已退役", "已售出", "已送出"],
        "acquisitionType": ["自购", "获赠", "其他"],
    },
    "subscriptions": {"cycle": ["每月", "每季", "每年"]},
    "consumables": {
        "kind": ["保质期到期", "周期更换"],
        "status": ["使用中", "已用完", "已丢弃"],
    },
}

INT_FIELDS = {
    "assets": ["id", "expectedYears"],
    "wishes": ["id"],
    "subscriptions": ["id", "remindDaysBefore"],
    "consumables": ["id", "cycleDays", "remindDaysBefore"],
    "loans": ["id", "assetId"],
}
NUMBER_FIELDS = {
    "assets": ["purchasePrice", "sellPrice"],
    "wishes": ["price"],
    "subscriptions": ["amount"],
}
BOOL_FIELDS = {
    "assets": ["includeInSummary"],
    "wishes": ["isPurchased"],
    "subscriptions": ["autoRenew", "isActive"],
}
LIST_FIELDS = {"assets": ["tags"]}
DATE_FIELDS = {
    "assets": ["purchaseDate", "sellDate"],
    "wishes": ["targetDate"],
    "subscriptions": ["nextDueDate"],
    "consumables": ["expireDate", "lastActionDate"],
    "loans": ["lendDate", "expectedReturnDate", "returnedDate"],
}


# ---------------- 基础工具 ----------------

def die(msg, code=1):
    print("[错误] " + msg)
    sys.exit(code)


def load(file_path):
    if not os.path.exists(file_path):
        die("找不到快照文件：%s（先在 App 导出，或运行 pull 拉取）" % file_path)
    try:
        with open(file_path, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception as e:
        die("读取快照失败（不是合法 JSON？）：%s" % e)


def save(file_path, data):
    with open(file_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")


def parse_date(text):
    try:
        return datetime.strptime(text, "%Y-%m-%d").date()
    except Exception:
        return None


def is_number(v):
    return isinstance(v, (int, float)) and not isinstance(v, bool)


def adb(args, serial=None, capture=True):
    cmd = ["adb"]
    if serial:
        cmd += ["-s", serial]
    cmd += args
    return subprocess.run(cmd, capture_output=capture, text=True, encoding="utf-8", errors="replace")


def to_console_safe():
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass


# ---------------- validate ----------------

def validate_data(data):
    errors = []
    if not isinstance(data, dict):
        return ["根节点必须是 JSON 对象"]
    if data.get("schemaVersion") != SCHEMA_VERSION:
        errors.append("schemaVersion 必须是 %d，当前是 %r" % (SCHEMA_VERSION, data.get("schemaVersion")))
    if not isinstance(data.get("appVersion"), str) or not data.get("appVersion"):
        errors.append("缺少 appVersion")
    if not isinstance(data.get("exportedAt"), str) or not data.get("exportedAt"):
        errors.append("缺少 exportedAt")
    cats = data.get("categories")
    if not isinstance(cats, list) or any(not isinstance(c, str) for c in cats):
        errors.append("categories 必须是字符串数组")

    for t in TYPES:
        items = data.get(t)
        if items is None:
            continue
        if not isinstance(items, list):
            errors.append("%s 必须是数组" % t)
            continue
        seen_ids = set()
        for idx, item in enumerate(items):
            where = "%s[%d]" % (t, idx)
            if not isinstance(item, dict):
                errors.append("%s 不是对象" % where)
                continue
            iid = item.get("id", 0)
            if not isinstance(iid, int) or isinstance(iid, bool) or iid < 0:
                errors.append("%s.id 必须是非负整数" % where)
            elif iid > 0:
                if iid in seen_ids:
                    errors.append("%s.id=%d 重复" % (where, iid))
                seen_ids.add(iid)
            for field, allowed in ENUMS.get(t, {}).items():
                val = item.get(field)
                if val is not None and val not in allowed:
                    errors.append("%s.%s=%r 不在允许值 %s 中" % (where, field, val, allowed))
            for field in INT_FIELDS.get(t, []):
                val = item.get(field)
                if val is not None and (not isinstance(val, int) or isinstance(val, bool)):
                    errors.append("%s.%s 必须是整数" % (where, field))
            for field in NUMBER_FIELDS.get(t, []):
                val = item.get(field)
                if val is not None and not is_number(val):
                    errors.append("%s.%s 必须是数字" % (where, field))
                elif val is not None and val < 0:
                    errors.append("%s.%s 不能为负数" % (where, field))
            for field in BOOL_FIELDS.get(t, []):
                val = item.get(field)
                if val is not None and not isinstance(val, bool):
                    errors.append("%s.%s 必须是 true/false" % (where, field))
            for field in LIST_FIELDS.get(t, []):
                val = item.get(field)
                if val is not None and (not isinstance(val, list) or any(not isinstance(x, str) for x in val)):
                    errors.append("%s.%s 必须是字符串数组" % (where, field))
            for field in DATE_FIELDS.get(t, []):
                val = item.get(field)
                if val is not None and val != "":
                    if not isinstance(val, str) or parse_date(val) is None:
                        errors.append("%s.%s=%r 不是 YYYY-MM-DD 日期" % (where, field, val))
    return errors


def cmd_validate(args):
    data = load(args.file)
    errors = validate_data(data)
    if errors:
        print("校验失败，共 %d 处问题：" % len(errors))
        for e in errors:
            print("  - " + e)
        sys.exit(1)
    print("校验通过：%s（schemaVersion=%s，appVersion=%s，导出于 %s）" % (
        args.file, data.get("schemaVersion"), data.get("appVersion"), data.get("exportedAt")))
    for t in TYPES:
        print("  %-14s %d 条" % (t, len(data.get(t, []))))


# ---------------- audit ----------------

def cmd_audit(args):
    data = load(args.file)
    today = date.today()
    issues = []

    def add(level, text):
        issues.append((level, text))

    assets = data.get("assets", [])
    name_count = {}
    asset_by_id = {}
    for a in assets:
        aid = a.get("id", 0)
        asset_by_id[aid] = a
        name = (a.get("name") or "").strip()
        if name:
            name_count[name] = name_count.get(name, 0) + 1
        label = "#%s %s" % (aid, name or "(无名称)")
        if not name:
            add("错误", "%s 缺少名称" % label)
        if not (a.get("location") or "").strip():
            add("建议", "%s 没填收纳位置" % label)
        if a.get("expectedYears", 0) in (0, None):
            add("可选", "%s 没设预期使用年限" % label)
        if a.get("acquisitionType", "自购") == "自购" and not a.get("purchasePrice"):
            add("建议", "%s 自购但没填购入价格（统计会算成 0）" % label)
        if a.get("status") == "已售出" and a.get("sellPrice") in (None, 0):
            add("建议", "%s 已售出但没填售价（回血统计不到）" % label)
        if a.get("status") != "服役中" and not a.get("sellDate"):
            add("可选", "%s 状态是「%s」但没填处置日期（统计不会归期）" % (label, a.get("status")))
        cat = (a.get("category") or "").strip()
        if cat in ("", "未分类"):
            add("可选", "%s 还是未分类" % label)
        pd = parse_date(a.get("purchaseDate") or "")
        if pd and pd > today:
            add("建议", "%s 购入日期 %s 在未来" % (label, a.get("purchaseDate")))
    for name, count in name_count.items():
        if count > 1:
            add("建议", "资产名称「%s」出现了 %d 次，注意区分" % (name, count))

    # 订阅
    monthly_total = 0.0
    cycle_div = {"每月": 1, "每季": 3, "每年": 12}
    for s in data.get("subscriptions", []):
        if not s.get("isActive", True):
            continue
        amount = s.get("amount") or 0
        monthly_total += amount / cycle_div.get(s.get("cycle", "每月"), 1)
        label = "#%s %s" % (s.get("id"), s.get("name"))
        due = parse_date(s.get("nextDueDate") or "")
        if due is None:
            add("错误", "订阅 %s 扣费日无效" % label)
        elif due < today:
            add("提醒", "订阅 %s 扣费日 %s 已过（打开 App 会自动按周期滚到未来，或手动续费）" % (label, due))

    # 耗材
    for c in data.get("consumables", []):
        if c.get("status", "使用中") != "使用中":
            continue
        label = "#%s %s" % (c.get("id"), c.get("name"))
        kind = c.get("kind", "保质期到期")
        if kind == "保质期到期":
            due = parse_date(c.get("expireDate") or "")
            if due is None:
                add("错误", "耗材 %s 是保质期类型但没填到期日" % label)
            elif due < today:
                add("提醒", "耗材 %s 已过期（到期日 %s）" % (label, due))
        else:
            last = parse_date(c.get("lastActionDate") or "")
            days = c.get("cycleDays")
            if last is None or not isinstance(days, int) or days <= 0:
                add("错误", "耗材 %s 是周期更换类型但缺上次更换日或周期天数" % label)
            else:
                due = last + timedelta(days=days)
                if due < today:
                    add("提醒", "耗材 %s 已超期该换（应于 %s 更换）" % (label, due))

    # 借出
    active_by_asset = {}
    for l in data.get("loans", []):
        if l.get("returnedDate"):
            continue
        aid = l.get("assetId")
        label = "借出#%s %s（资产 #%s）" % (l.get("id"), l.get("borrower"), aid)
        active_by_asset.setdefault(aid, []).append(l.get("borrower"))
        exp = parse_date(l.get("expectedReturnDate") or "")
        if exp and exp < today:
            add("提醒", "%s 已逾期未还（预计 %s）" % (label, exp))
        if aid not in asset_by_id:
            add("错误", "%s 关联的资产不存在" % label)
        elif asset_by_id[aid].get("status") != "服役中":
            add("建议", "%s 但资产状态是「%s」" % (label, asset_by_id[aid].get("status")))
    for aid, borrowers in active_by_asset.items():
        if len(borrowers) > 1:
            add("建议", "资产 #%s 同时有多条未归还的借出记录：%s" % (aid, "、".join(str(b) for b in borrowers)))

    order = {"错误": 0, "提醒": 1, "建议": 2, "可选": 3}
    issues.sort(key=lambda x: order.get(x[0], 9))
    print("== 掌物数据体检 ==")
    print("资产 %d 件 / 心愿 %d 条 / 订阅 %d 条（活跃月均 ¥%.2f）/ 耗材 %d 条 / 借出 %d 条" % (
        len(assets), len(data.get("wishes", [])), len(data.get("subscriptions", [])),
        monthly_total, len(data.get("consumables", [])), len(data.get("loans", []))))
    if not issues:
        print("没有发现问题。")
        return
    counts = {}
    for level, _ in issues:
        counts[level] = counts.get(level, 0) + 1
    print("共 %d 条：%s" % (len(issues), "、".join("%s %d" % (k, counts[k]) for k in order if k in counts)))
    for level, text in issues:
        print("  [%s] %s" % (level, text))


# ---------------- list ----------------

LIST_COLUMNS = {
    "assets": [("id", "ID"), ("name", "名称"), ("status", "状态"), ("acquisitionType", "来源"),
               ("purchasePrice", "价格/估值"), ("purchaseDate", "购入日"), ("category", "分类"),
               ("location", "位置"), ("expectedYears", "年限")],
    "wishes": [("id", "ID"), ("name", "名称"), ("price", "目标价"), ("targetDate", "目标日期"), ("isPurchased", "已买")],
    "subscriptions": [("id", "ID"), ("name", "名称"), ("amount", "金额"), ("cycle", "周期"),
                      ("nextDueDate", "下次扣费"), ("isActive", "启用")],
    "consumables": [("id", "ID"), ("name", "名称"), ("kind", "类型"), ("expireDate", "到期日"),
                    ("cycleDays", "周期天"), ("lastActionDate", "上次更换"), ("status", "状态")],
    "loans": [("id", "ID"), ("assetId", "资产ID"), ("borrower", "借出人"), ("lendDate", "借出日"),
              ("expectedReturnDate", "预计归还"), ("returnedDate", "已归还")],
}


def cmd_list(args):
    data = load(args.file)
    items = data.get(args.type, [])
    if args.filter:
        kw = args.filter.lower()
        items = [it for it in items if kw in json.dumps(it, ensure_ascii=False).lower()]
    cols = LIST_COLUMNS[args.type]
    print("%s（%d 条）" % (args.type, len(items)))
    print(" | ".join(title for _, title in cols))
    for it in items:
        row = []
        for field, _ in cols:
            v = it.get(field)
            if v is None:
                v = ""
            elif isinstance(v, bool):
                v = "是" if v else "否"
            row.append(str(v))
        print(" | ".join(row))


# ---------------- set ----------------

def convert_value(field, raw, t):
    if field in BOOL_FIELDS.get(t, []):
        low = raw.strip().lower()
        if low in ("true", "1", "yes", "y", "是"):
            return True
        if low in ("false", "0", "no", "n", "否"):
            return False
        raise ValueError("%s 需要 true/false，收到 %r" % (field, raw))
    if field in INT_FIELDS.get(t, []):
        return int(raw.strip())
    if field in NUMBER_FIELDS.get(t, []):
        return float(raw.strip())
    if field in LIST_FIELDS.get(t, []):
        parts = raw.replace("，", ",").split(",")
        return [p.strip() for p in parts if p.strip()]
    if field in DATE_FIELDS.get(t, []):
        raw = raw.strip()
        if raw == "":
            return ""
        if parse_date(raw) is None:
            raise ValueError("%s 需要 YYYY-MM-DD 格式，收到 %r" % (field, raw))
        return raw
    return raw


def cmd_set(args):
    data = load(args.file)
    t = args.type
    if not args.set:
        die("至少需要一个 --set 字段=值")
    changes = {}
    for pair in args.set:
        if "=" not in pair:
            die("--set 需要写成 字段=值，收到 %r" % pair)
        field, raw = pair.split("=", 1)
        field = field.strip()
        try:
            changes[field] = convert_value(field, raw, t)
        except ValueError as e:
            die(str(e))
    items = data.setdefault(t, [])

    if args.add:
        item = {"id": 0}
        item.update(changes)
        if t in ("subscriptions", "consumables", "wishes") and not item.get("name"):
            die("新增 %s 必须带 name" % t)
        if t == "loans" and (not item.get("borrower") or not item.get("assetId")):
            die("新增 loans 必须带 borrower 和 assetId")
        items.append(item)
        save(args.output or args.file, data)
        print("已新增 %s 记录（id=0，导入 App 时自动分配新 id）：%s" % (t, json.dumps(item, ensure_ascii=False)))
        return

    if args.id is None:
        die("修改已有记录需要 --id；新增请加 --add")
    target = next((it for it in items if it.get("id") == args.id), None)
    if target is None:
        die("%s 里找不到 id=%s 的记录（用 list 看看现有 id）" % (t, args.id))
    if "id" in changes and changes["id"] != args.id:
        die("不允许通过 --set 修改 id")
    before = copy.deepcopy(target)
    target.update(changes)
    errors = validate_data(data)
    if errors:
        # 改坏了就回滚，不写盘
        target.clear()
        target.update(before)
        print("修改后校验不通过，已放弃本次修改：")
        for e in errors:
            print("  - " + e)
        sys.exit(1)
    save(args.output or args.file, data)
    print("已修改 %s#%s：" % (t, args.id))
    for k, v in changes.items():
        print("  %s: %r -> %r" % (k, before.get(k), v))
    print("提示：文件已保存，执行 push 后由 App 直接合并落库（无需在 App 里手动确认）")


def cmd_ensure_category(args):
    data = load(args.file)
    cats = data.setdefault("categories", [])
    name = args.name.strip()
    if not name:
        die("分类名不能为空")
    if name in cats:
        print("分类「%s」已存在" % name)
        return
    cats.append(name)
    save(args.file, data)
    print("已添加分类「%s」（导入 App 时只补缺，不改已有分类）" % name)


# ---------------- pull / push ----------------

def _broadcast(action, serial=None):
    """发广播触发 App 的 SnapshotCommandReceiver（只允许 shell 调，普通 App 没有 DUMP 权限）"""
    return adb(["shell", "am", "broadcast", "-a", action, "-n", RECEIVER], serial=serial)


def _wait_gone(path, serial=None, timeout=6.0):
    """等 App 删掉来件文件（= 已读走并落库）"""
    deadline = time.time() + timeout
    while time.time() < deadline:
        r = adb(["shell", "ls", path], serial=serial)
        if r.returncode != 0:
            return True
        time.sleep(0.3)
    return False


def _find_legacy_snapshot(serial=None):
    """回退：在公共下载目录里找最新的 zhangwu-snapshot*.json（旧版手动导出留下的）"""
    candidates = []
    for d in LEGACY_DIRS:
        ls = adb(["shell", "ls", "-t", d + "/zhangwu-snapshot*.json 2>/dev/null"], serial=serial)
        if ls.returncode == 0 and ls.stdout.strip():
            candidates.extend(line.strip() for line in ls.stdout.strip().splitlines() if line.strip())
    best_mtime = None
    remote = None
    for path in candidates:
        st = adb(["shell", "stat", "-c", "%Y", path], serial=serial)
        try:
            mtime = int(st.stdout.strip())
        except Exception:
            mtime = 0
        if best_mtime is None or mtime > best_mtime:
            best_mtime = mtime
            remote = path
    return remote


def cmd_pull(args):
    out = args.output or args.file
    # 1) 先让 App 把当前数据导出到自己的外部文件目录（删旧文件 → 发广播 → 等新文件出现）
    adb(["shell", "mkdir", "-p", APP_EXT_DIR], serial=args.device)
    adb(["shell", "rm", "-f", REMOTE_FILE], serial=args.device)
    r = _broadcast(ACTION_EXPORT, serial=args.device)
    remote = None
    if r.returncode == 0 and "Broadcast completed" in (r.stdout or ""):
        deadline = time.time() + 8.0
        while time.time() < deadline:
            time.sleep(0.3)
            ls = adb(["shell", "ls", REMOTE_FILE], serial=args.device)
            if ls.returncode == 0 and ls.stdout.strip():
                remote = REMOTE_FILE
                break
    if not remote:
        # 兼容旧版：回退扫描公共下载目录里手动导出的快照
        remote = _find_legacy_snapshot(args.device)
    if not remote:
        die("没拿到快照：确认手机已连电脑并开启 USB 调试、掌物已安装并至少打开过一次"
            "（导出按钮已移到电脑端，由本脚本通过 adb 广播触发 App 导出）")
    r = adb(["pull", remote, out], serial=args.device)
    if r.returncode != 0:
        print(r.stdout)
        print(r.stderr)
        die("adb pull 失败：确认手机已连电脑并开启 USB 调试")
    print("已拉取 %s -> %s" % (remote, out))


def cmd_push(args):
    src = args.input or args.file
    data = load(src)
    errors = validate_data(data)
    if errors:
        print("快照校验不通过，已拒绝推送：")
        for e in errors:
            print("  - " + e)
        sys.exit(1)
    # 1) 推到 App 外部文件目录的来件文件名（先建目录，防首次使用目录不存在）
    adb(["shell", "mkdir", "-p", APP_EXT_DIR], serial=args.device)
    r = adb(["push", src, REMOTE_IN_FILE], serial=args.device)
    if r.returncode != 0:
        print(r.stdout)
        print(r.stderr)
        die("adb push 失败：确认手机已连电脑并开启 USB 调试")
    # 2) 广播让 App 读走来件并按合并计划落库（只更新/新增，不删记录、不动图片）
    r = _broadcast(ACTION_APPLY, serial=args.device)
    if r.returncode != 0 or "Broadcast completed" not in (r.stdout or ""):
        print(r.stdout)
        print(r.stderr)
        die("广播未送达 App：确认掌物已安装、未被强行停止")
    if _wait_gone(REMOTE_IN_FILE, serial=args.device):
        print("已推送并合并落库（只更新/新增，不删已有记录、不动图片）")
    else:
        print("已推送到手机并发出合并指令，但 App 尚未确认处理（可能被系统后台限制，打开一次掌物再试）")


# ---------------- 入口 ----------------

def build_parser():
    p = argparse.ArgumentParser(description="掌物 · 电脑端 Agent 数据工具（纯本地，走 adb + 快照 JSON）")
    p.add_argument("--file", default=DEFAULT_FILE, help="本地快照文件路径，默认 %s" % DEFAULT_FILE)
    sub = p.add_subparsers(dest="cmd", required=True)

    sp = sub.add_parser("pull", help="让 App 导出最新快照并拉取到电脑")
    sp.add_argument("--output", default=None)
    sp.add_argument("--device", default=None, help="adb 设备序列号（多设备时指定）")
    sp.set_defaults(func=cmd_pull)

    sp = sub.add_parser("push", help="把快照推给 App 并直接合并落库（无界面）")
    sp.add_argument("--input", default=None)
    sp.add_argument("--device", default=None)
    sp.set_defaults(func=cmd_push)

    sp = sub.add_parser("validate", help="校验快照格式")
    sp.set_defaults(func=cmd_validate)

    sp = sub.add_parser("audit", help="数据体检：缺位置/缺年限/到期/逾期/重名等")
    sp.set_defaults(func=cmd_audit)

    sp = sub.add_parser("list", help="列出某类记录")
    sp.add_argument("--type", required=True, choices=TYPES)
    sp.add_argument("--filter", default=None, help="按关键词过滤（匹配整条记录任意字段）")
    sp.set_defaults(func=cmd_list)

    sp = sub.add_parser("set", help="修改/新增一条记录（只改本地快照文件）")
    sp.add_argument("--type", required=True, choices=TYPES)
    sp.add_argument("--id", type=int, default=None, help="要修改的记录 id")
    sp.add_argument("--add", action="store_true", help="新增一条（id 写 0，App 导入时自动分配）")
    sp.add_argument("--set", action="append", default=[], metavar="字段=值")
    sp.add_argument("--output", default=None, help="另存到指定文件（默认覆盖原文件）")
    sp.set_defaults(func=cmd_set)

    sp = sub.add_parser("ensure-category", help="添加新分类到快照 categories")
    sp.add_argument("name")
    sp.set_defaults(func=cmd_ensure_category)
    return p


def main():
    to_console_safe()
    args = build_parser().parse_args()
    args.func(args)


if __name__ == "__main__":
    main()