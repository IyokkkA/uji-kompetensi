# -*- coding: utf-8 -*-
"""Rapikan layout Beranda: kartu target kalori ke atas, jarak kartu, ukuran
kartu hidrasi/kalori terbakar disamakan, hapus kotak foto di Makanan Terakhir,
dan bulatkan kotak ikon."""
import io, sys

path = "app/src/main/res/layout/activity_main.xml"
s = io.open(path, encoding="utf-8").read()
original = s

# ---------------------------------------------------------------- 1. pindah kartu
start = s.index("            <!-- Daily Nutrition Card -->")
end = s.index("            <!-- Ringkasan mingguan")
block = s[start:end]
s = s[:start] + s[end:]

g = s.index("            <!-- Greeting -->")
s = s[:g] + block + s[g:]

# ------------------------------------------------- 2. tombol Detail ke pojok kanan
old_header = """                        <LinearLayout
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:orientation="vertical">

                            <TextView
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:text="@string/s_target_kalori_harian\""""
new_header = """                        <LinearLayout
                            android:layout_width="0dp"
                            android:layout_height="wrap_content"
                            android:layout_weight="1"
                            android:orientation="vertical">

                            <TextView
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:text="@string/s_target_kalori_harian\""""
assert old_header in s
s = s.replace(old_header, new_header, 1)

old_link = """                        <TextView
                            android:id="@+id/tvDetailLink"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="@string/s_detail"
                            android:textColor="@color/primary"
                            android:textSize="12sp"
                            android:textStyle="bold"
                            android:layout_marginStart="8dp" />"""
new_link = """                        <TextView
                            android:id="@+id/tvDetailLink"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginStart="8dp"
                            android:background="@drawable/bg_chip_rounded"
                            android:clickable="true"
                            android:focusable="true"
                            android:paddingStart="12dp"
                            android:paddingTop="6dp"
                            android:paddingEnd="12dp"
                            android:paddingBottom="6dp"
                            android:text="@string/s_detail"
                            android:textColor="@color/primary"
                            android:textSize="12sp"
                            android:textStyle="bold" />"""
assert old_link in s
s = s.replace(old_link, new_link, 1)

# ------------------------------------------------------ 3. jarak ke kartu komunitas
s = s.replace(
    """            <LinearLayout
                android:id="@+id/cardCommunity"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginBottom="12dp\"""",
    """            <LinearLayout
                android:id="@+id/cardCommunity"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="16dp"
                android:layout_marginBottom="12dp\"""",
    1,
)

# ------------------------------------- 4. dua kartu telemetri: tinggi sama persis
s = s.replace(
    """                <androidx.cardview.widget.CardView
                    android:layout_width="0dp"
                    android:layout_height="wrap_content"
                    android:layout_weight="1"
                    android:layout_marginEnd="6dp\"""",
    """                <androidx.cardview.widget.CardView
                    android:layout_width="0dp"
                    android:layout_height="match_parent"
                    android:layout_weight="1"
                    android:layout_marginEnd="6dp\"""",
    1,
)
s = s.replace(
    """                <androidx.cardview.widget.CardView
                    android:layout_width="0dp"
                    android:layout_height="wrap_content"
                    android:layout_weight="1"
                    android:layout_marginStart="6dp\"""",
    """                <androidx.cardview.widget.CardView
                    android:layout_width="0dp"
                    android:layout_height="match_parent"
                    android:layout_weight="1"
                    android:layout_marginStart="6dp\"""",
    1,
)

# ------------------------------- 5. Makanan Terakhir: buang kotak foto & beri id
photo_tpl = """                        <LinearLayout
                            android:layout_width="44dp"
                            android:layout_height="44dp"
                            android:background="@color/surface_container_high"
                            android:gravity="center"
                            android:layout_marginEnd="12dp">

                            <ImageView
                                android:layout_width="match_parent"
                                android:layout_height="match_parent"
                                android:contentDescription="Meal"
                                android:scaleType="centerCrop"
                                app:srcCompat="@drawable/ic_meal_%d" />
                        </LinearLayout>

"""
for n in (1, 2):
    piece = photo_tpl % n
    assert piece in s, "blok foto %d" % n
    s = s.replace(piece, "", 1)

s = s.replace(
    """                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="@string/s_lihat_semua"
                        android:textColor="@color/primary"
                        android:textSize="14sp"
                        android:textStyle="bold" />""",
    """                    <TextView
                        android:id="@+id/tvSeeAll"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:background="?attr/selectableItemBackground"
                        android:clickable="true"
                        android:focusable="true"
                        android:paddingStart="8dp"
                        android:paddingTop="4dp"
                        android:paddingEnd="8dp"
                        android:paddingBottom="4dp"
                        android:text="@string/s_lihat_semua"
                        android:textColor="@color/primary"
                        android:textSize="14sp"
                        android:textStyle="bold" />""",
    1,
)

# ------------------------------------------------------- 6. bulatkan kotak ikon/chip
for old, new in [
    ('android:background="@color/primary_light"', 'android:background="@drawable/bg_icon_primary"'),
    ('android:background="@color/water_light"', 'android:background="@drawable/bg_icon_water"'),
    ('android:background="@color/primary_container"', 'android:background="@drawable/bg_chip_rounded"'),
    ('android:background="@color/surface_variant"', 'android:background="@drawable/bg_panel_rounded"'),
]:
    s = s.replace(old, new)

# Kotak ikon di banner tips memakai warna primary penuh.
s = s.replace(
    """                <LinearLayout
                    android:layout_width="32dp"
                    android:layout_height="32dp"
                    android:background="@drawable/bg_icon_primary\"""",  # placeholder, tidak dipakai
    """                <LinearLayout
                    android:layout_width="32dp"
                    android:layout_height="32dp"
                    android:background="@drawable/bg_icon_primary\"""",
    1,
)
s = s.replace(
    """                <LinearLayout
                    android:layout_width="32dp"
                    android:layout_height="32dp"
                    android:background="@color/primary"
                    android:gravity="center"
                    android:layout_marginEnd="12dp">""",
    """                <LinearLayout
                    android:layout_width="32dp"
                    android:layout_height="32dp"
                    android:background="@drawable/bg_icon_solid_primary"
                    android:gravity="center"
                    android:layout_marginEnd="12dp">""",
    1,
)

io.open(path, "w", encoding="utf-8", newline="\n").write(s)
print("activity_main.xml diperbarui (%d -> %d karakter)" % (len(original), len(s)))
