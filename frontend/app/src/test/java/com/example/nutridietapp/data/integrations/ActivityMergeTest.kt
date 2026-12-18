package com.example.nutridietapp.data.integrations

import com.example.nutridietapp.data.ActivityEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tes untuk aturan penggabungan aktivitas tracker ke log harian.
 *
 * Yang dijaga di sini adalah dua hal yang paling mahal kalau salah:
 *  1. Sinkron berulang tidak menggandakan sesi yang sama.
 *  2. Riwayat menampilkan tanggal terbaru lebih dulu, termasuk hari-hari lama
 *     yang baru masuk saat tracker pertama kali dihubungkan.
 */
class ActivityMergeTest {

    private fun pulled(
        externalId: String,
        dayKey: String = "2026-11-25",
        createdAt: Long = 1_000L
    ) = PulledActivity(
        externalId = externalId,
        dayKey = dayKey,
        type = "Lari",
        minutes = 30,
        kcal = 240,
        note = "Health Connect · sesi lari",
        createdAt = createdAt
    )

    @Test
    fun `aktivitas baru memakai id ext supaya bisa dilacak`() {
        val result = ActivityMerge.newActivities(listOf(pulled("strava-111")), emptySet())

        assertEquals(1, result.size)
        assertEquals("ext:strava-111", result.first().id)
        assertEquals("2026-11-25", result.first().dayKey)
        assertEquals(30, result.first().minutes)
    }

    @Test
    fun `sinkron kedua tidak menambah baris yang sama`() {
        val first = ActivityMerge.newActivities(listOf(pulled("strava-111")), emptySet())
        val ids = first.map { it.id }.toSet()

        val second = ActivityMerge.newActivities(listOf(pulled("strava-111")), ids)

        assertTrue("harus kosong saat diulang", second.isEmpty())
    }

    @Test
    fun `duplikat di dalam satu respons juga disaring`() {
        val result = ActivityMerge.newActivities(
            listOf(pulled("strava-111"), pulled("strava-111"), pulled("strava-222")),
            emptySet()
        )

        assertEquals(2, result.size)
    }

    @Test
    fun `sesi berbeda menghasilkan dua baris dengan asal yang benar`() {
        val result = ActivityMerge.newActivities(
            listOf(pulled("hc-aaa"), pulled("hc-bbb")),
            emptySet()
        )

        assertEquals(2, result.size)
        assertEquals("HEALTH CONNECT", ActivityMerge.sourceLabel(result[0]))
        assertEquals("HEALTH CONNECT", ActivityMerge.sourceLabel(result[1]))
    }

    @Test
    fun `baris strava lama tetap dikenali untuk data yang sudah terlanjur masuk`() {
        val lama = ActivityEntry(
            id = "ext:strava-998877",
            dayKey = "2026-11-25",
            type = "Lari",
            minutes = 45,
            kcal = 360
        )

        assertEquals("STRAVA", ActivityMerge.sourceLabel(lama))
    }

    @Test
    fun `catatan manual tidak punya label sumber`() {
        val manual = ActivityEntry(
            id = "9b0c-uuid",
            dayKey = "2026-11-28",
            type = "Gym",
            minutes = 40,
            kcal = 280
        )

        assertNull(ActivityMerge.sourceLabel(manual))
    }

    @Test
    fun `riwayat dikelompokkan per tanggal terbaru dulu`() {
        val items = listOf(
            ActivityEntry("a", "2026-11-24", "Bersepeda", 45, 320, createdAt = 10L),
            ActivityEntry("b", "2026-11-26", "Lari", 20, 160, createdAt = 20L),
            ActivityEntry("c", "2026-11-26", "Gym", 30, 200, createdAt = 30L),
            ActivityEntry("d", "2026-11-25", "Lari", 30, 240, createdAt = 40L)
        )

        val grouped = ActivityMerge.groupByDay(items)

        assertEquals(listOf("2026-11-26", "2026-11-25", "2026-11-24"), grouped.map { it.first })
        // Di dalam satu tanggal, yang lebih baru muncul lebih dulu.
        assertEquals(listOf("c", "b"), grouped.first().second.map { it.id })
    }

    @Test
    fun `riwayat dibatasi jumlah hari`() {
        val items = (1..20).map { day ->
            ActivityEntry(
                id = "id-$day",
                dayKey = "2026-11-%02d".format(day),
                type = "Lari",
                minutes = 10,
                kcal = 80
            )
        }

        assertEquals(5, ActivityMerge.groupByDay(items, limitDays = 5).size)
    }
}
