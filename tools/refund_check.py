# -*- coding: utf-8 -*-
"""离线核对退款冲减：用和 Kotlin RefundMatcher 一致的规则跑导出的 95588 短信，打印匹配/未匹配和净支出。

用法: py -3 -I tools/refund_check.py 素材/sms_inbox_all.txt
"""
import re
import sys
from collections import defaultdict
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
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
PARTIAL_WINDOW_MS = 7 * 24 * 3600 * 1000


def parse_inner(text):
    text = text.strip()
    seps = [i for i in (text.find("-"), text.find("－")) if i >= 0]
    if not seps:
        return text, None, text
    sep = min(seps)
    left, merchant = text[:sep].strip(), text[sep + 1:].strip()
    channel = max((c for c in CHANNELS if left.endswith(c)), key=len, default=None)
    tx_type = left[:-len(channel)].strip() if channel else left
    return tx_type, channel, merchant


def norm(text):
    return text.strip().rstrip("… 　").strip()


def brand(text):
    n = norm(text)
    idx = next((i for i, ch in enumerate(n) if ch in "(（"), -1)
    if idx >= 2:
        head = n[:idx].strip()
        if len(head) >= 2:
            return head
    return n


def same_merchant(a, b):
    na, nb = norm(a), norm(b)
    if na == nb:
        return True
    ba, bb = brand(a), brand(b)
    return len(ba) >= 2 and ba == bb and na != nb


def load_records(path):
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
        tx_type, channel, merchant = parse_inner(m.group(7))
        amount = int(round(float(m.group(8).replace(",", "")) * 100))
        year = datetime.fromtimestamp(recv / 1000).year
        dt = datetime(year, int(m.group(2)), int(m.group(3)), int(m.group(4)), int(m.group(5)))
        if dt.timestamp() * 1000 - recv > 24 * 3600 * 1000:
            dt = dt.replace(year=year - 1)
        records.append(dict(
            card=m.group(1), dt=dt, recv=recv, direction=m.group(6), tx_type=tx_type,
            channel=channel, merchant=merchant, amount=amount,
        ))
    records.sort(key=lambda r: (r["dt"], r["recv"]))
    for i, r in enumerate(records):
        r["order"] = i
    return records


def main(path):
    records = load_records(path)
    expenses = [r for r in records if r["direction"] == "支出" and r["tx_type"] not in TRANSFER_TYPES]
    refunds = [r for r in records if r["tx_type"] == "退款"]
    remaining = {id(e): e["amount"] for e in expenses}
    refunded = defaultdict(int)
    matched, unmatched = [], []

    def latest(cands):
        return max(cands, key=lambda e: (e["dt"], e["order"])) if cands else None

    for rf in refunds:
        cands = [e for e in expenses if e["card"] == rf["card"] and
                 (e["dt"] < rf["dt"] or (e["dt"] == rf["dt"] and e["order"] < rf["order"])) and
                 remaining[id(e)] > 0]
        pick = (
            latest([e for e in cands if e["channel"] == rf["channel"] and e["amount"] == rf["amount"]
                    and remaining[id(e)] == e["amount"] and same_merchant(e["merchant"], rf["merchant"])])
            or latest([e for e in cands if e["channel"] == rf["channel"] and same_merchant(e["merchant"], rf["merchant"])
                       and (rf["dt"] - e["dt"]).total_seconds() * 1000 <= PARTIAL_WINDOW_MS
                       and rf["amount"] <= remaining[id(e)]])
            or latest([e for e in cands if e["channel"] == rf["channel"] and e["amount"] == rf["amount"]
                       and remaining[id(e)] == e["amount"]])
        )
        if pick:
            remaining[id(pick)] -= rf["amount"]
            refunded[id(pick)] += rf["amount"]
            matched.append((rf, pick))
        else:
            unmatched.append(rf)

    full = sum(1 for e in expenses if 0 < refunded[id(e)] == e["amount"])
    partial = sum(1 for e in expenses if 0 < refunded[id(e)] < e["amount"])
    print(f"消费支出 {len(expenses)} 笔，退款 {len(refunds)} 条：匹配 {len(matched)}，未匹配 {len(unmatched)}")
    print(f"整笔冲减 {full} 笔，部分冲减 {partial} 笔")
    for rf in unmatched:
        print(f"  未匹配退款 {rf['dt']:%m-%d %H:%M} {rf['amount'] / 100:8.2f} 元  {rf['merchant']}")
    for rf, e in matched:
        if rf["amount"] != e["amount"]:
            print(f"  部分退款 {rf['dt']:%m-%d %H:%M} 退 {rf['amount'] / 100:.2f} <- 支出 {e['amount'] / 100:.2f} {e['merchant']}")

    gross = sum(e["amount"] for e in expenses)
    net = sum(e["amount"] - refunded[id(e)] for e in expenses)
    print(f"\n消费支出合计：冲减前 {gross / 100:.2f} 元，冲减后 {net / 100:.2f} 元，减少 {(gross - net) / 100:.2f} 元")
    monthly = defaultdict(lambda: [0, 0])
    for e in expenses:
        key = (e["dt"].year, e["dt"].month)
        monthly[key][0] += e["amount"]
        monthly[key][1] += e["amount"] - refunded[id(e)]
    print("有退款的月份（冲减前 -> 冲减后）：")
    for (year, month), (g, n) in sorted(monthly.items()):
        if g != n:
            print(f"  {year}-{month:02d}: {g / 100:9.2f} -> {n / 100:9.2f}")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else str(ROOT / "素材" / "sms_inbox_all.txt"))
