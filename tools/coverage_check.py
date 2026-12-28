# -*- coding: utf-8 -*-
"""离线评估分类覆盖率：用和 Kotlin 端一致的字典/品牌别名/关键词规则跑一遍导出的 95588 短信。

用法: py -3 -I tools/coverage_check.py 素材/sms_inbox_all.txt
"""
import re
import sys
from collections import Counter, defaultdict
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TSV = ROOT / "app" / "src" / "main" / "resources" / "builtin_merchant_categories.tsv"

ROW_RE = re.compile(r"^Row: \d+ address=(.*?), date=(\d+), body=(.*)$")
BODY_RE = re.compile(
    r"^\s*尾号(\d{4})卡\s*(\d{1,2})月(\d{1,2})日\s*(\d{1,2})[:：](\d{2})\s*"
    r"(?:(?:手机银行|网上银行|营业网点|工商银行)\s*)?"
    r"(支出|收入|存入|转入|转出|代扣|退款)\s*[（(]\s*(.+?)\s*[)）]\s*"
    r"([\d,]+(?:\.\d{1,2})?)\s*元\s*[，,]\s*余额\s*([\d,]+(?:\.\d{1,2})?)\s*元"
)
CHANNELS = ["财付通", "支付宝", "网银在线", "云闪付", "银联", "京东支付", "美团支付", "抖音支付",
            "翼支付", "和包支付", "拼多多支付"]
TRANSFER_TYPES = {"跨行汇款", "银证转账", "理财", "金融付款"}
EARLY_RULES = [
    ("生活服务", ["医院", "医学院", "药房", "医药", "药店", "诊所", "体检", "口腔", "电话卡"]),
    ("购物", ["旅行用品"]),
]
KEYWORD_RULES = [
    ("出行", ["滴滴", "高德", "轨道", "地铁", "公交", "铁路", "中铁", "航空", "机场", "酒店", "宾馆",
            "旅店", "民宿", "旅行", "旅游", "携程", "去哪儿", "同程", "艺龙", "酷讯", "汉庭", "智行",
            "蒜芽", "打车", "出行", "火车", "机票", "哈啰", "单车", "微旅通"]),
    ("餐饮", ["便利", "超市", "零食", "好想来", "赵一鸣", "鲜果", "水果", "售货机", "餐饮", "餐厅",
            "饭店", "面馆", "面店", "粉馆", "盖饭", "盖码饭", "盖浇", "烤肉", "烧烤", "串串", "火锅",
            "自助", "生煎", "咖啡", "奶茶", "蜜雪", "瑞幸", "面包", "蛋糕", "点心", "汉堡", "炸鸡",
            "包子", "饺子", "卤味", "卤蛋", "凉菜", "食品", "米线", "麻辣烫", "饿了么", "拉扎斯",
            "三快", "美团", "外卖", "烟酒", "每一天", "7-Eleven", "7-11", "Fantuan", "锅盔",
            "夹馍", "驴蹄子面", "羊杂", "羊肉面", "汤锅", "菠菜面", "大肉面", "沙县", "蘸水菜",
            "华润万家", "蜜饯", "果干"]),
    ("购物", ["京东", "旗舰店", "专营店", "专卖店", "得物", "拼多多", "格物致品", "天猫", "淘宝",
            "唯品会", "商贸", "百货", "电子商务", "服饰", "配饰", "家居", "数码", "旗舰", "供应链",
            "贸易", "抖音月付", "成人用品"]),
    ("生活服务", ["医院", "医学院", "药房", "医药", "药店", "诊所", "体检", "口腔", "缴费", "话费", "电费",
              "水费", "燃气", "物业", "理发", "美容", "健身", "网吧", "网咖", "电竞", "娱乐", "影城",
              "电影", "网游", "打印", "快印", "图文", "维修", "鲜花", "花店", "快递", "洗浴",
              "足疗", "洗衣", "长安大学", "服务费"]),
    ("留学·生活费", ["微信转账", "留学", "换汇"]),
]
TXTYPE_FALLBACK = {"缴费": "生活服务", "跨行汇款": "其他", "银证转账": "其他", "理财": "其他",
                   "金融付款": "其他", "银联消费": "其他"}
MEAL_HOURS = {6, 7, 8, 9, 10, 11, 12, 13, 14, 17, 18, 19, 20, 21}


def normalize(s):
    return s.strip().rstrip("… 　").strip()


def brand_key(s):
    n = normalize(s)
    idx = next((i for i, ch in enumerate(n) if ch in "(（"), -1)
    if idx >= 2:
        head = n[:idx].strip()
        if len(head) >= 2:
            return head
    return n


def load_dict():
    raw = {}
    for line in TSV.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) >= 2:
            raw[normalize(parts[0])] = parts[1].strip()
    result = dict(raw)
    brands = defaultdict(set)
    for merchant, cat in raw.items():
        b = brand_key(merchant)
        if len(b) >= 2 and b != merchant:
            brands[b].add(cat)
    for b, cats in brands.items():
        if b not in result and len(cats) == 1:
            result[b] = next(iter(cats))
    return result


def categorize(merchant, tx_type, builtin):
    key = normalize(merchant)
    if key:
        brand = brand_key(merchant)
        for k in (key, brand):
            if k in builtin:
                return builtin[k], "BUILTIN"
        if len(key) >= 4:
            best, best_len = None, 0
            for dk, cat in builtin.items():
                if len(dk) < 4:
                    continue
                if dk.startswith(key) or key.startswith(dk):
                    if len(dk) > best_len:
                        best, best_len = cat, len(dk)
            if best:
                return best, "BUILTIN"
    for cat, words in EARLY_RULES:
        if any(w in merchant for w in words):
            return cat, "KEYWORD"
    for cat, words in KEYWORD_RULES:
        if any(w in merchant for w in words):
            return cat, "KEYWORD"
    if tx_type in TXTYPE_FALLBACK:
        return TXTYPE_FALLBACK[tx_type], "TXTYPE"
    return "其他", "DEFAULT"


def parse_inner(inner):
    inner = inner.strip()
    sep = min([i for i in (inner.find("-"), inner.find("－")) if i >= 0], default=-1)
    if sep < 0:
        return inner, inner
    left, merchant = inner[:sep].strip(), inner[sep + 1:].strip()
    channel = max((c for c in CHANNELS if left.endswith(c)), key=len, default=None)
    tx_type = left[:-len(channel)].strip() if channel else left
    return tx_type, merchant


def main(path):
    builtin = load_dict()
    rows = []
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        m = ROW_RE.match(line)
        if m and "95588" in m.group(1):
            rows.append((int(m.group(2)), m.group(3)))
    rows.sort()
    records = []
    for recv, body in rows:
        m = BODY_RE.match(body.strip())
        if not m:
            continue
        tx_type, merchant = parse_inner(m.group(7))
        if m.group(6) != "支出" or tx_type in TRANSFER_TYPES:
            continue
        amount = int(round(float(m.group(9).replace(",", "")) * 100))
        year = datetime.fromtimestamp(recv / 1000).year
        dt = datetime(year, int(m.group(2)), int(m.group(3)), int(m.group(4)), int(m.group(5)))
        if dt.timestamp() * 1000 - recv > 24 * 3600 * 1000:
            dt = dt.replace(year=year - 1)
        cat, src = categorize(merchant, tx_type, builtin)
        records.append(dict(merchant=merchant, amount=amount, cat=cat, src=src, dt=dt))

    total = len(records)
    by_src = Counter(r["src"] for r in records)
    by_cat = Counter(r["cat"] for r in records)
    print(f"消费支出记录: {total} 笔")
    print("来源分布:", dict(by_src))
    auto = total - by_cat.get("其他", 0)
    print(f"自动归类率(不落其他): {auto}/{total} = {auto / total:.1%}")
    print("类别分布:", dict(by_cat))

    pending = defaultdict(list)
    for r in records:
        if r["cat"] == "其他":
            pending[r["merchant"]].append(r)
    print(f"\n仍待人工归类的商户: {len(pending)} 个")
    for merchant, items in sorted(pending.items(), key=lambda kv: (-sum(i["amount"] for i in kv[1]), -len(kv[1]))):
        suggestion = None
        amounts = {i["amount"] for i in items}
        days = {i["dt"].day for i in items}
        months = {(i["dt"].year, i["dt"].month) for i in items}
        if len(items) >= 3 and len(amounts) == 1 and len(days) == 1 and len(months) >= 3:
            suggestion = "生活服务"
        small = [i for i in items if i["amount"] <= 8000]
        if len(small) >= 3 and sum(1 for i in small if i["dt"].hour in MEAL_HOURS) * 10 >= len(small) * 6:
            suggestion = "餐饮"
        print(f"  {len(items):2d} 笔 {sum(i['amount'] for i in items)/100:9.2f} 元  {merchant}  -> 建议: {suggestion or '-'}")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else str(ROOT / "素材" / "sms_inbox_all.txt"))
