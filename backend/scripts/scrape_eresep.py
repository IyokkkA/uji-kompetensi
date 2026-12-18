"""
Pengambil data produk kemasan dari eresep.com (sumber publik).

Halaman produk memuat: nomor izin BPOM, kategori, produsen, dan tabel informasi nilai gizi
(takaran saji, energi, protein, karbohidrat, lemak). Semua angka diambil apa adanya dari
halaman itu dan URL sumbernya ikut disimpan supaya bisa diperiksa ulang.

Hasil: .logs/source/products.json
"""

import json
import re
import sys
import time
import urllib.request

BASE = "https://www.eresep.com"
UA = {"User-Agent": "Mozilla/5.0 (compatible; NutridietAdmin/1.0)"}
MAX_PRODUCTS = int(sys.argv[1]) if len(sys.argv) > 1 else 320

# Kategori yang relevan untuk aplikasi gizi (bukan sabun/shampo/rokok).
FOOD_CATEGORIES = {
    "mie instant", "snack", "makanan ringan", "biskuit", "wafer", "permen", "cokelat",
    "minuman", "susu", "kopi", "teh", "sereal", "roti", "bumbu", "saus", "kecap",
    "makanan instan", "makanan kaleng", "selai", "sirup", "es krim", "yogurt",
    "makanan bayi", "tepung", "minyak", "gula", "madu", "daging olahan", "nugget",
    "sosis", "keju", "mentega", "air mineral", "minuman serbuk", "minuman bubuk",
    "makanan beku", "pasta", "mie", "kerupuk", "keripik", "sereal sarapan",
}


def fetch(url: str) -> str:
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=30) as r:
        return r.read().decode("utf-8", "ignore")


def flat(html: str) -> str:
    text = re.sub(r"<[^>]+>", " ", html)
    text = text.replace("&nbsp;", " ").replace("&amp;", "&")
    return re.sub(r"\s+", " ", text)


def num(value: str | None) -> float | None:
    if not value:
        return None
    try:
        return float(value.replace(",", "."))
    except ValueError:
        return None


def parse(html: str, url: str) -> dict | None:
    t = flat(html)

    def after(pattern: str, group: int = 1):
        m = re.search(pattern, t)
        return m.group(group).strip() if m else None

    name = after(r"<title>([^<|]+)", 1) or ""
    h1 = re.search(r"<h1[^>]*>(.*?)</h1>", html, re.S)
    if h1:
        name = re.sub(r"<[^>]+>", " ", h1.group(1))
        name = re.sub(r"\s+", " ", name).strip()

    bpom = after(r"(BPOM RI [A-Z]{2} ?[0-9]{6,})")
    category = after(r"Kategori[^A-Za-z0-9]{0,40}([A-Za-z0-9 /&.,-]{2,40})")
    producer = after(r"Produk Oleh[^A-Za-z0-9]{0,40}([A-Za-z0-9 /&.,()-]{2,60})")

    serving = after(r"Takaran Saji[^0-9]{0,40}([0-9]+(?:[.,][0-9]+)?\s*(?:g|ml|mL|gram))")
    energy = after(r"Energi Total[^0-9]{0,30}([0-9]+)")
    protein = after(r"Protein[^0-9]{0,20}([0-9]+(?:[.,][0-9]+)?)")
    carbs = after(r"Karbohidrat total[^0-9]{0,30}([0-9]+(?:[.,][0-9]+)?)")
    fat = after(r"Lemak total[^0-9]{0,30}([0-9]+(?:[.,][0-9]+)?)")

    if not serving or not energy:
        return None

    grams = num(re.match(r"([0-9.,]+)", serving).group(1)) if re.match(r"[0-9.,]+", serving) else None
    unit = "ml" if "ml" in serving.lower() else "g"

    return {
        "name": name,
        "url": url,
        "bpom": bpom,
        "category_raw": (category or "").strip(),
        "producer": producer,
        "serving_value": grams,
        "serving_unit": unit,
        "kcal": int(float(energy)),
        "protein_g": num(protein),
        "carbs_g": num(carbs),
        "fat_g": num(fat),
    }


def main() -> None:
    slugs: list[str] = []
    page = 1
    while len(slugs) < MAX_PRODUCTS * 2 and page <= 80:
        try:
            html = fetch(f"{BASE}/produk/?page={page}")
        except Exception as e:  # noqa: BLE001
            print(f"halaman {page} gagal: {e}", flush=True)
            break
        found = re.findall(r'href="(?:https://www\.eresep\.com)?(/produk/[^"?]+)"', html)
        found = [f for f in dict.fromkeys(found)]
        if not found:
            print(f"halaman {page}: kosong, berhenti", flush=True)
            break
        for f in found:
            if f not in slugs:
                slugs.append(f)
        print(f"halaman {page}: +{len(found)} (total {len(slugs)})", flush=True)
        page += 1
        time.sleep(0.3)

    results = []
    seen = set()
    for i, slug in enumerate(slugs):
        if len(results) >= MAX_PRODUCTS:
            break
        url = BASE + slug
        try:
            html = fetch(url)
        except Exception as e:  # noqa: BLE001
            print(f"gagal {slug}: {e}", flush=True)
            continue
        item = parse(html, url)
        if not item:
            continue
        cat = item["category_raw"].lower()
        if not any(food in cat for food in FOOD_CATEGORIES):
            continue
        if item["name"].lower() in seen:
            continue
        seen.add(item["name"].lower())
        results.append(item)
        if (i + 1) % 10 == 0:
            print(f"  {i+1}/{len(slugs)} diproses, {len(results)} tersimpan", flush=True)
        time.sleep(0.25)

    with open(".logs/source/products.json", "w", encoding="utf-8") as f:
        json.dump(results, f, ensure_ascii=False, indent=1)

    print(f"selesai: {len(results)} produk dari {len(slugs)} tautan", flush=True)


if __name__ == "__main__":
    main()
