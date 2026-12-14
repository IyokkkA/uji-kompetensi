"""
Ambil data label produk Indonesia dari Open Food Facts (cgi/search.pl).

Untuk tiap kata kunci merek, ambil produk yang punya:
  - nama + merek
  - isi bersih (quantity, mis. "68 g" / "350 ml")
  - energi & gizi per 100 g/ml

Angka per kemasan dihitung dari per-100 g dikali isi bersih, jadi konsisten dengan
kebiasaan produsen mencantumkan "per sajian = 1 bungkus".

Hasil: .logs/source/off_products.json
"""

import json
import re
import sys
import time
import urllib.parse
import urllib.request

UA = {"User-Agent": "NutridietAdmin/1.0 (data import, dev@nutridiet.local)"}
OUT = ".logs/source/off_products.json"

BRANDS = [
    "indomie", "sarimi", "mie sedaap", "pop mie", "supermi", "chitato", "lays", "taro",
    "qtela", "tango", "oreo", "roma", "biskuat", "beng beng", "astor", "silverqueen",
    "cadbury", "kitkat", "pringles", "cheetos", "doritos", "nabati", "richeese",
    "better", "sozzis", "momogi", "piattos", "jetz", "sari roti", "prochiz", "kraft",
    "teh botol", "tebs", "frestea", "floridina", "pulpy", "buavita", "ultra milk",
    "indomilk", "milo", "dancow", "bear brand", "cimory", "yakult", "pocari", "mizone",
    "isoplus", "hydro coco", "ale-ale", "you c1000", "nutriboost", "aqua", "ades",
    "coca cola", "fanta", "sprite", "pepsi", "red bull", "kratingdaeng", "kapal api",
    "good day", "kopiko", "nescafe", "torabika", "luwak white", "sosro", "teh gelas",
    "okky", "vit c", "hydro", "tropicana slim", "gery", "khong guan", "mayora",
    "dua kelinci", "frisian flag", "omela", "sukro", "kacang dua kelinci", "hati",
]

API = "https://world.openfoodfacts.org/cgi/search.pl"


def fetch(url: str) -> dict:
    """Open Food Facts membatasi permintaan; coba beberapa kali dengan jeda."""
    last = None
    for attempt in range(3):
        try:
            req = urllib.request.Request(url, headers=UA)
            with urllib.request.urlopen(req, timeout=40) as r:
                return json.loads(r.read().decode("utf-8", "ignore"))
        except Exception as e:  # noqa: BLE001
            last = e
            time.sleep(8 * (attempt + 1))
    raise last  # type: ignore[misc]


def pack_size(quantity: str | None) -> tuple[float | None, str]:
    """'68 g' -> (68, 'g'); '350 ml' -> (350, 'ml')"""
    if not quantity:
        return None, "g"
    m = re.search(r"([0-9]+(?:[.,][0-9]+)?)\s*(kg|g|ml|l|cl)\b", quantity.lower())
    if not m:
        return None, "g"
    value = float(m.group(1).replace(",", "."))
    unit = m.group(2)
    if unit == "kg":
        return value * 1000, "g"
    if unit == "l":
        return value * 1000, "ml"
    if unit == "cl":
        return value * 10, "ml"
    return value, ("ml" if unit == "ml" else "g")


def num(nutriments: dict, key: str) -> float | None:
    value = nutriments.get(key)
    if value is None:
        return None
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def main() -> None:
    seen: set[str] = set()
    results: list[dict] = []

    for brand in BRANDS:
        url = f"{API}?search_terms={urllib.parse.quote(brand)}&json=1&page_size=40" \
              "&fields=code,product_name,brands,quantity,nutriments,countries_tags"
        try:
            payload = fetch(url)
        except Exception as e:  # noqa: BLE001
            print(f"{brand}: gagal ({e})", flush=True)
            continue

        added = 0
        for p in payload.get("products", []):
            name = (p.get("product_name") or "").strip()
            qty = p.get("quantity")
            nut = p.get("nutriments") or {}
            kcal100 = num(nut, "energy-kcal_100g")
            grams, unit = pack_size(qty)
            if not name or kcal100 is None or not grams:
                continue
            countries = " ".join(p.get("countries_tags") or []).lower()
            # Sebagian produk Indonesia tidak punya tag negara; cukup tolak yang jelas lain.
            if countries and "indonesia" not in countries:
                continue
            key = name.lower()
            if key in seen:
                continue
            seen.add(key)

            factor = grams / 100.0
            results.append({
                "name": name,
                "brands": (p.get("brands") or "").strip(),
                "barcode": p.get("code"),
                "pack_value": grams,
                "pack_unit": unit,
                "kcal": round(kcal100 * factor),
                "protein_g": round((num(nut, "proteins_100g") or 0) * factor, 1),
                "carbs_g": round((num(nut, "carbohydrates_100g") or 0) * factor, 1),
                "fat_g": round((num(nut, "fat_100g") or 0) * factor, 1),
                "source": f"https://world.openfoodfacts.org/product/{p.get('code')}",
            })
            added += 1

        print(f"{brand}: +{added} (total {len(results)})", flush=True)
        time.sleep(3.0)

    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(results, f, ensure_ascii=False, indent=1)

    print(f"selesai: {len(results)} produk", flush=True)


if __name__ == "__main__":
    main()
