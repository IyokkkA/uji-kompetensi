"""
Kumpulkan produk kemasan Indonesia: nomor izin dari BPOM, nilai gizi dari label.

Dua sumber, dua peran yang berbeda:

* **BPOM (cekbpom.pom.go.id)** — daftar resmi produk terdaftar: nama, merek,
  nomor izin (MD/ML), pendaftar, masa berlaku. BPOM tidak menerbitkan nilai gizi.
* **Open Food Facts** — nilai gizi per 100 g yang dibaca dari label kemasan oleh
  komunitas. Dipakai HANYA kalau nama produknya benar-benar cocok dengan produk BPOM,
  supaya tidak ada angka gizi yang ditempel ke produk yang salah.

Keluaran: storage/app/bpom-foods.json (siap diimpor lewat `php artisan bpom:import`).

Aturan yang dipegang: kalau gizi tidak ditemukan, produk **tidak** dimasukkan. Lebih baik
katalog lebih kecil tetapi setiap angka bisa dipertanggungjawabkan.
"""

import json
import re
import subprocess
import sys
import time
import urllib.parse

BPOM = "https://cekbpom.pom.go.id"
OFF = "https://search.openfoodfacts.org/search"
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"

# Kata kunci luas: kategori yang paling sering dicatat pengguna aplikasi diet.
SEARCHES = [
    "air mineral", "air kelapa", "teh", "teh celup", "kopi", "kopi sachet", "susu",
    "susu UHT", "susu bubuk", "biskuit", "wafer", "keripik", "snack", "mie instan",
    "sereal", "sambal", "saus", "kecap", "cokelat", "permen", "yogurt", "jus",
    "minuman isotonik", "roti", "selai", "bubur instan", "kue kering",
    "minuman serbuk", "madu", "sarden", "kornet", "nugget", "sosis", "bakso",
    "bumbu instan", "tepung", "gula", "minyak goreng", "margarin", "keju", "es krim",
    "kacang", "kerupuk", "sirup", "jamu", "minuman rasa buah", "minuman susu",
    "protein", "vitamin", "agar", "puding", "abon", "dendeng", "ikan kaleng",
]

STOP = {"dan", "with", "the", "rasa", "asa", "isi", "dari", "untuk", "per", "tanpa"}


def curl(args):
    out = subprocess.run(
        ["curl", "-s", "--max-time", "45", "-H", "User-Agent: " + UA, *args],
        capture_output=True, text=True, encoding="utf-8", errors="ignore",
    )
    return out.stdout


def bpom_session():
    html = curl(["-c", "tmp/bpom_cookies.txt", BPOM + "/all-produk"])
    m = re.search(r'csrf-token" content="([^"]+)"', html)
    return m.group(1) if m else ""


def bpom_query(token, keyword, size=100):
    body = json.dumps({
        "draw": 1, "start": 0, "length": size,
        "search": {"value": urllib.parse.quote(keyword), "regex": "false"},
    })
    raw = curl([
        "-b", "tmp/bpom_cookies.txt",
        "-H", "X-Requested-With: XMLHttpRequest",
        "-H", "X-CSRF-TOKEN: " + token,
        "-H", "Content-Type: application/json",
        "-X", "POST", BPOM + "/produk-dt/all", "-d", body,
    ])
    try:
        return json.loads(raw).get("data") or []
    except json.JSONDecodeError:
        return []


def norm_code(value):
    m = re.search(r"(MD|ML)\s*(\d+)", (value or "").upper())
    return f"{m.group(1)} {m.group(2)}" if m else ""


def words(text):
    return {w for w in re.split(r"[^a-z0-9]+", (text or "").lower())
            if len(w) > 2 and w not in STOP}


def brand_of(row):
    brands = (row.get("PRODUCT_BRANDS") or "").strip()
    if brands:
        return re.split(r"[,/]", brands)[0].strip()
    name = (row.get("PRODUCT_NAME") or "").strip()
    return name.split(" ")[0] if name else ""


def off_nutrition(brand, name):
    """Cari gizi label di Open Food Facts; None kalau tidak ada yang cocok."""
    query = f"{brand} {name}".strip()
    url = (OFF + "?q=" + urllib.parse.quote(query) + "&page_size=5")
    raw = curl([url])
    try:
        hits = json.loads(raw).get("hits") or []
    except json.JSONDecodeError:
        return None

    target = words(name) | words(brand)
    best, best_score = None, 0.0
    for hit in hits:
        nutriments = hit.get("nutriments") or {}
        kcal = nutriments.get("energy-kcal_100g")
        protein = nutriments.get("proteins_100g")
        carbs = nutriments.get("carbohydrates_100g")
        fat = nutriments.get("fat_100g")
        if kcal is None or protein is None or carbs is None or fat is None:
            continue
        if not (0 < float(kcal) < 950):
            continue

        hit_name = hit.get("product_name") or hit.get("product_name_en") or ""
        hit_brand = hit.get("brands") or ""
        if isinstance(hit_brand, list):
            hit_brand = " ".join(hit_brand)
        score = len(target & words(hit_name + " " + hit_brand)) / max(len(target), 1)
        if score > best_score:
            best, best_score = hit, score

    # Butuh kecocokan nama yang kuat; kalau ragu, produk dilewati.
    if not best or best_score < 0.5:
        return None

    nutriments = best.get("nutriments") or {}
    return {
        "kcal": round(float(nutriments["energy-kcal_100g"]), 1),
        "protein_g": round(float(nutriments["proteins_100g"]), 1),
        "carbs_g": round(float(nutriments["carbohydrates_100g"]), 1),
        "fat_g": round(float(nutriments["fat_100g"]), 1),
        "fiber_g": round(float(nutriments.get("fiber_100g") or 0), 1),
        "matched_name": (best.get("product_name") or "").strip(),
        "off_code": best.get("code") or "",
        "match_score": round(best_score, 2),
    }


def main():
    target = int(sys.argv[1]) if len(sys.argv) > 1 else 250

    token = bpom_session()
    if not token:
        print("gagal mengambil token BPOM")
        return

    seen = {}
    for keyword in SEARCHES:
        rows = bpom_query(token, keyword)
        for row in rows:
            if (row.get("STATUS") or "").lower() != "berlaku":
                continue
            code = norm_code(row.get("PRODUCT_REGISTER"))
            if not code or code in seen:
                continue
            name = (row.get("PRODUCT_NAME") or "").strip()
            if not name:
                continue
            seen[code] = {
                "name": name.title(),
                "brand": brand_of(row).title(),
                "package_code": code,
                "registrar": (row.get("REGISTRAR") or "").strip().title(),
                "valid_until": (row.get("PRODUCT_EXPIRED") or "").strip(),
            }
        print(f"  {keyword}: {len(rows)} baris (total unik {len(seen)})", flush=True)
        time.sleep(0.4)

    # Fakta resmi BPOM selalu disimpan, walau nilai gizinya tidak ditemukan:
    # nomor izin, pendaftar, dan masa berlaku tetap berguna untuk verifikasi.
    with open("storage/app/bpom-catalogue.json", "w", encoding="utf-8") as fh:
        json.dump(list(seen.values()), fh, ensure_ascii=False, indent=1)
    print(f"katalog BPOM: {len(seen)} produk -> storage/app/bpom-catalogue.json", flush=True)

    print(f"\nBPOM: {len(seen)} produk unik. Mencari gizi label...", flush=True)

    out = []
    for i, item in enumerate(seen.values(), 1):
        nutrition = off_nutrition(item["brand"], item["name"])
        if nutrition:
            item.update(nutrition)
            item["source"] = "BPOM + Open Food Facts"
            out.append(item)
        if i % 25 == 0:
            print(f"  {i}/{len(seen)} diperiksa, {len(out)} punya gizi", flush=True)
        if len(out) >= target:
            print("  target tercapai, berhenti mencari", flush=True)
            break

    json.dump(out, open("storage/app/bpom-foods.json", "w", encoding="utf-8"),
              ensure_ascii=False, indent=1)
    print(f"\nselesai: {len(out)} produk bergizi ditulis ke storage/app/bpom-foods.json")


if __name__ == "__main__":
    main()
