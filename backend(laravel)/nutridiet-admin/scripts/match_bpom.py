"""
Pass kedua: cari nomor izin BPOM untuk produk yang nomornya belum cocok.

Aturan ketat supaya tidak salah tempel nomor:
  - merek produk kita harus muncul di data BPOM,
  - jenis produknya sama (mie / keripik / biskuit / susu / kopi / minuman / sarden / bumbu),
  - kesamaan kata nama >= 0,7.

Keluaran: storage/app/bpom-matched.json
"""

import json
import re
import subprocess
import sys
import time
import urllib.parse

BASE = "https://cekbpom.pom.go.id"
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"
STOP = {"rasa", "dan", "with", "the", "yang", "untuk"}

TYPES = {
    "mie": ("mie", "noodle", "bakmi"),
    "keripik": ("keripik", "chips", "krip", "snack"),
    "biskuit": ("biskuit", "biscuit", "wafer", "malkist", "kue"),
    "susu": ("susu", "milk", "uht"),
    "kopi": ("kopi", "coffee"),
    "minuman": ("minuman", "juice", "jus", "soda", "teh", "drink"),
    "sarden": ("sarden", "sardines", "ikan"),
    "bumbu": ("bumbu", "saus", "sauce", "seasoning"),
}


def curl(args):
    return subprocess.run(
        ["curl", "-s", "--max-time", "45", "-H", f"User-Agent: {UA}", *args],
        capture_output=True, text=True, encoding="utf-8", errors="ignore",
    ).stdout


def session():
    html = curl(["-c", "tmp/bpom_cookies.txt", f"{BASE}/all-produk"])
    m = re.search(r'csrf-token" content="([^"]+)"', html)
    return m.group(1) if m else ""


def query(token, value, size=100):
    body = json.dumps({
        "draw": 1, "start": 0, "length": size,
        "search": {"value": value, "regex": "false"},
    })
    raw = curl([
        "-b", "tmp/bpom_cookies.txt",
        "-H", "X-Requested-With: XMLHttpRequest",
        "-H", f"X-CSRF-TOKEN: {token}",
        "-H", "Content-Type: application/json",
        "-X", "POST", f"{BASE}/produk-dt/all", "-d", body,
    ])
    try:
        return json.loads(raw).get("data") or []
    except json.JSONDecodeError:
        return []


def words(text):
    return {w for w in re.split(r"[^a-z0-9]+", text.lower()) if len(w) > 2 and w not in STOP}


def types_of(text):
    low = text.lower()
    return {k for k, keys in TYPES.items() if any(x in low for x in keys)}


def main():
    src = sys.argv[1] if len(sys.argv) > 1 else "storage/app/bpom-verified.json"
    items = json.load(open(src, encoding="utf-8"))
    token = session()
    if not token:
        print("gagal mengambil token BPOM")
        return

    matched = 0
    for item in items:
        if item.get("bpom_status") == "terverifikasi":
            continue

        name = item["name"]
        target = words(name)
        want_types = types_of(name)
        tokens = [w for w in re.split(r"[^A-Za-z0-9]+", name) if len(w) > 3]
        primary = tokens[0].lower() if tokens else ""

        best, best_score = None, 0.0
        for kw in {primary, name.split()[0]}:
            if not kw:
                continue
            for row in query(token, urllib.parse.quote(kw)):
                if (row.get("STATUS") or "").lower() != "berlaku":
                    continue
                reg = row.get("PRODUCT_REGISTER") or ""
                if not reg.startswith(("MD", "ML")):
                    continue
                bpom_name = row.get("PRODUCT_NAME") or ""
                hay = (bpom_name + " " + (row.get("PRODUCT_BRANDS") or "")).lower()
                if primary and primary not in hay:
                    continue
                if want_types and not (want_types & types_of(bpom_name)):
                    continue
                score = len(target & words(bpom_name)) / max(len(target), 1)
                if score > best_score:
                    best, best_score = row, score
            time.sleep(0.4)
            if best_score >= 0.7:
                break

        if best and best_score >= 0.7:
            item["bpom_status"] = "dikoreksi"
            item["bpom_register"] = best.get("PRODUCT_REGISTER")
            item["bpom_name"] = best.get("PRODUCT_NAME")
            item["bpom_package"] = best.get("PRODUCT_PACKAGE")
            item["bpom_registrar"] = best.get("REGISTRAR")
            item["bpom_valid_until"] = best.get("PRODUCT_EXPIRED")
            matched += 1
            print(f"  COCOK {best.get('PRODUCT_REGISTER'):18} {name[:38]:40} -> {(best.get('PRODUCT_NAME') or '')[:38]}", flush=True)
        time.sleep(0.4)

    json.dump(items, open("storage/app/bpom-matched.json", "w", encoding="utf-8"),
              ensure_ascii=False, indent=1)
    print(f"pass kedua: {matched} produk dapat nomor BPOM baru")


if __name__ == "__main__":
    main()
