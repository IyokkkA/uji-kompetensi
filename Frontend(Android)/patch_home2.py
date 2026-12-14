# -*- coding: utf-8 -*-
"""Susun ulang Beranda: sapaan paling atas -> target kalori -> catat lagi ->
motivasi dinamis -> sisanya tetap. Tips statis dihapus."""
import io

path = "app/src/main/res/layout/activity_main.xml"
s = io.open(path, encoding="utf-8").read()

M_CARD = "            <!-- Daily Nutrition Card -->"
M_GREET = "            <!-- Greeting -->"
M_BANNER = "            <!-- Banner geser"
M_FAV = "            <!-- Catat cepat"
M_REST = "            <!-- Target harian visual"
M_TIPS = "            <!-- Tips Banner"
END = "\n        </LinearLayout>\n    </androidx.core.widget.NestedScrollView>"

i_card = s.index(M_CARD)
i_greet = s.index(M_GREET)
i_banner = s.index(M_BANNER)
i_fav = s.index(M_FAV)
i_rest = s.index(M_REST)
i_tips = s.index(M_TIPS)
i_end = s.index(END)

seg_card = s[i_card:i_greet]
seg_greet = s[i_greet:i_banner]
seg_banner = s[i_banner:i_fav]
seg_fav = s[i_fav:i_rest]
seg_rest = s[i_rest:i_tips]

MOTIVATION = """            <!-- Motivasi hari ini: satu kalimat yang dihitung dari catatan hari ini,
                 plus satu tombol aksi supaya kalimatnya bisa langsung ditindaklanjuti. -->
            <LinearLayout
                android:id="@+id/cardMotivation"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginBottom="14dp"
                android:background="@drawable/bg_card"
                android:orientation="vertical"
                android:padding="16dp">

                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:gravity="center_vertical"
                    android:orientation="horizontal">

                    <LinearLayout
                        android:layout_width="32dp"
                        android:layout_height="32dp"
                        android:background="@drawable/bg_icon_primary"
                        android:gravity="center">

                        <ImageView
                            android:layout_width="20dp"
                            android:layout_height="20dp"
                            android:contentDescription="@string/home_motivation_title"
                            android:scaleType="centerInside"
                            app:srcCompat="@drawable/ic_bolt"
                            app:tint="@color/primary" />
                    </LinearLayout>

                    <TextView
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_marginStart="10dp"
                        android:layout_weight="1"
                        android:text="@string/home_motivation_title"
                        android:textColor="@color/on_surface_variant"
                        android:textSize="11sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <TextView
                    android:id="@+id/tvMotivation"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="10dp"
                    android:textColor="@color/on_surface"
                    android:textSize="14sp" />

                <Button
                    android:id="@+id/btnMotivationAction"
                    style="@style/Widget.Nutridiet.Button.Tonal"
                    android:layout_width="wrap_content"
                    android:layout_height="40dp"
                    android:layout_marginTop="12dp"
                    android:minWidth="0dp"
                    android:paddingStart="16dp"
                    android:paddingEnd="16dp"
                    android:textSize="12sp" />
            </LinearLayout>

"""

new = (
    "            <!-- Scrollable content -->\n"
    + seg_greet
    + seg_card
    + seg_fav
    + MOTIVATION
    + seg_banner
    + seg_rest
)
s = s[:i_card] + new + s[i_end:]

io.open(path, "w", encoding="utf-8", newline="\n").write(s)
print("order sekarang:")
for line in s.splitlines():
    if line.strip().startswith("<!--") and ("Greeting" in line or "Daily Nutrition" in line
            or "Catat cepat" in line or "Motivasi" in line or "Banner geser" in line
            or "Target harian visual" in line or "Ringkasan mingguan" in line or "Tips" in line):
        print("  ", line.strip()[:70])
