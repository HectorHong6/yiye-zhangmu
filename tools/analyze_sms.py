# -*- coding: utf-8 -*-
"""分析导出的短信收件箱：筛选 95588 工行动账短信，统计商户/渠道/类型。"""
import re
import sys
from collections import Counter, defaultdict
from datetime import datetime

ROW_RE = re.compile(r"^Row: \d+ address=(.*?), date=(\d+), body=(.*)$")
BODY_RE = re.compile(
    r"^\s*尾号(\d{4})卡\s*(\d{1,2})月(\d{1,2})日\s*(\d{1,2})[:：](\d{2})\s*"
    r"(支出|收入|存入|转入|转出|代扣|退款)\s*[（(]\s*([^()（）]+?)\s*[)）]\s*"
    r"([\d,]+(?:\.\d{1,2})?)\s*元\s*[，,]\s*余额\s*([\d,]+(?:\.\d{1,2})?)\s*元"
)
CHANNELS = ["财付通", "支付宝", "云闪付", "银联", "京东支付", "美团支付", "抖音支付", "翼支付", "和包支付", "拼多多支付"]


def cents(s):
    return int(round(float(s.replace(",", "")) * 100))


def main(path):
    rows = []
    with open(path, "r", encoding="utf-8") as f:
        for line in f:
            m = ROW_RE.match(line.rstrip("\n"))
            if not m:
                continue
            rows.append((m.group(1), int(m.group(2)), m.group(3)))

    icbc = [(a, d, b) for (a, d, b) in rows if "95588" in a]
    print(f"收件箱短信总数: {len(rows)}, 95588 短信数: {len(icbc)}")
    if not icbc:
        return
    print("95588 时间范围:", datetime.fromtimestamp(icbc[0][1] / 1000), "~", datetime.fromtimestamp(icbc[-1][1] / 1000))

    parsed, unparsed = [], []
    for a, d, b in icbc:
        m = BODY_RE.match(b.strip())
        if not m:
            unparsed.append((d, b))
            continue
        inner = m.group(7).strip()
        sep = max(inner.find("-"), inner.find("－"))
        if sep < 0:
            tx_type, channel, merchant = inner, None, inner
        else:
            left, merchant = inner[:sep].strip(), inner[sep + 1 :].strip()
            channel = max((c for c in CHANNELS if left.endswith(c)), key=len, default=None)
            tx_type = left[: -len(channel)].strip() if channel else left
        parsed.append(
            dict(
                recv=d,
                card=m.group(1),
                month=int(m.group(2)),
                day=int(m.group(3)),
                hour=int(m.group(4)),
                minute=int(m.group(5)),
                direction=m.group(6),
                tx_type=tx_type,
                channel=channel,
                merchant=merchant,
                amount=cents(m.group(8)),
                balance=cents(m.group(9)),
                raw=b,
            )
        )

    print(f"成功解析: {len(parsed)}, 未解析(其他工行短信): {len(unparsed)}")
    print("\n=== 未解析样例(最多 15 条) ===")
    for d, b in unparsed[:15]:
        print(f"  {datetime.fromtimestamp(d / 1000):%Y-%m-%d %H:%M} {b[:90]}")

    print("\n=== 方向统计 ===")
    c = Counter(p["direction"] for p in parsed)
    for k, v in c.most_common():
        print(f"  {k}: {v}")
    print("\n=== 业务类型统计 ===")
    for k, v in Counter(p["tx_type"] for p in parsed).most_common():
        print(f"  {k}: {v}")
    print("\n=== 渠道统计 ===")
    for k, v in Counter(p["channel"] for p in parsed).most_common():
        print(f"  {k}: {v}")

    print("\n=== 商户 TOP 100 (按笔数) ===")
    stat = defaultdict(lambda: [0, 0])
    for p in parsed:
        if p["direction"] == "支出":
            stat[p["merchant"]][0] += 1
            stat[p["merchant"]][1] += p["amount"]
    for merchant, (cnt, total) in sorted(stat.items(), key=lambda kv: (-kv[1][0], -kv[1][1]))[:100]:
        print(f"  {cnt:3d} 笔  {total / 100:9.2f} 元  {merchant}")

    print(f"\n=== 商户总数: {len(stat)} ===")
    print("\n=== 支出月度汇总 ===")
    mon = defaultdict(lambda: [0, 0])
    for p in parsed:
        if p["direction"] == "支出":
            key = (p["month"],)
            mon[key][0] += 1
            mon[key][1] += p["amount"]
    for (mo,), (cnt, total) in sorted(mon.items()):
        print(f"  {mo:2d}月: {cnt:4d} 笔  {total / 100:9.2f} 元")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "sms_inbox_all.txt")
