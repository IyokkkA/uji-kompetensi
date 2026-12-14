"""
Cocokkan produk kita dengan database resmi BPOM (cekbpom.pom.go.id).

Cara kerja:
  1. Ambil kata kunci merek dari nama produk (kata pertama yang bermakna).
  2. Panggil endpoint resmi POST /produk-dt/all dengan kata kunci itu (bukan nomor,
     karena kolom nomor registrasi tidak bisa dicari langsung).
  3. Cocokkan nama produk dengan skor kesamaan kata; ambil yang tertinggi.
  4. Kalau nomor registrasi kita sama dengan hasil BPOM -> "terverifikasi".
     Kalau nomor kita berbeda/tidak ada -> "dikoreksi" dan nomor BPOM yang dipakai.

Keluaran: storage/app/bpom-verified.json
"""

import json
import re
import subprocess
import sys
import time
import urllib.parse

BASE = "https://cekbpom.pom.go.id"
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"
STOP = {"rasa", "asa", "the", "dan", "with", "mi", "mie"}


def curl(args: list[str]) -> str:
    out = subprocess.run(
        ["curl", "-s", "--max-time", "45", "-H", f"User-Agent: {UA}", *args],
        capture_output=True, text=True, encoding="utf-8", errors="ignore",
    )
    return out.stdout


def new_session() -> str:
    html = curl(["-c", "tmp/bpom_cookies.txt", f"{BASE}/all-produk"])
    m = re.search(r'csrf-token" content="([^"]+)"', html)
    return m.group(1) if m else ""


def query(token: str, value: str, size: int = 100) -> list[dict]:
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


def code_only(value: str | None) -> str:
    m = re.search(r"(MD|ML)\s*(\d+)", (value or "").upper())
    return f"{m.group(1)} {m.group(2)}" if m else ""


def words(text: str) -> set[str]:
    return {w for w in re.split(r"[^a-z0-9]+", text.lower()) if len(w) > 2 and w not in STOP}


def keywords(name: str) -> list[str]:
    tokens = [w for w in re.split(r"[^A-Za-z0-9]+", name) if len(w) > 2]
    if not tokens:
        return []
    first = tokens[0]
    out = [first]
    if len(tokens) > 1:
        out.append(first + " " + tokens[1])
    return out


def main() -> None:
    src = sys.argv[1] if len(sys.argv) > 1 else "storage/app/import-packaged.json"
    items = json.load(open(src, encoding="utf-8"))

    token = new_session()
    if not token:
        print("gagal mengambil token BPOM")
        return

    verified = corrected = missing = 0

    for item in items:
        name = item["name"]
        ours = code_only(item.get("package_code"))
        best, best_score = None, 0.0
        target = words(name)

        for kw in keywords(name):
            rows = query(token, urllib.parse.quote(kw))
            for row in rows:
                if (row.get("STATUS") or "").lower() != "berlaku":
                    continue
                reg = code_only(row.get("PRODUCT_REGISTER"))
                if not (reg.startswith("MD") or reg.startswith("ML")):
                    continue
                score = len(target & words(row.get("PRODUCT_NAME") or "")) / max(len(target), 1)
                if ours and reg == ours:
                    score += 0.5
                if score > best_score:
                    best, best_score = row, score
            if best_score >= 0.55:
                break
            time.sleep(0.4)

        # Koreksi hanya diterima kalau merek produk kita benar-benar muncul di data BPOM.
        brand_ok = False
        if best:
            haystack = ((best.get("PRODUCT_BRANDS") or "") + " "
                        + (best.get("PRODUCT_NAME") or "")).lower()
            primary = next((w for w in re.split(r"[^A-Za-z0-9]+", name) if len(w) > 3), "")
            brand_ok = primary.lower() in haystack

        if best and best_score >= 0.45 and brand_ok:
            reg = code_only(best.get("PRODUCT_REGISTER"))
            item["bpom_register"] = reg
            item["bpom_name"] = best.get("PRODUCT_NAME")
            item["bpom_brand"] = best.get("PRODUCT_BRANDS")
            item["bpom_package"] = best.get("PRODUCT_PACKAGE")
            item["bpom_registrar"] = best.get("REGISTRAR")
            item["bpom_valid_until"] = best.get("PRODUCT_EXPIRED")
            if ours and reg == ours:
                item["bpom_status"] = "terverifikasi"
                verified += 1
            else:
                item["bpom_status"] = "dikoreksi"
                corrected += 1
            print(f"  {item['bpom_status']:13} {reg:18} {name[:40]:42} -> {(best.get('PRODUCT_NAME') or '')[:40]}",
                  flush=True)
        else:
            item["bpom_status"] = "tidak ditemukan"
            missing += 1
            print(f"  tidak ditemukan {name[:60]}", flush=True)
        time.sleep(0.4)

    json.dump(items, open("storage/app/bpom-verified.json", "w", encoding="utf-8"),
              ensure_ascii=False, indent=1)
    print(f"selesai: terverifikasi {verified} · dikoreksi {corrected} · tidak ditemukan {missing}")


if __name__ == "__main__":
    main()
