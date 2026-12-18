package com.example.nutridietapp.data.api

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Alamat server adalah pintu masuk semua kredensial: email, kata sandi, dan token
 * Bearer. Test ini mengunci aturannya — HTTP polos hanya boleh untuk loopback
 * (`adb reverse` saat demo USB), sisanya wajib HTTPS.
 */
class ApiConfigUrlTest {

    @Test
    fun loopback_boleh_http() {
        assertNull(ApiConfig.validateBaseUrl("http://127.0.0.1:8000/api/"))
        assertNull(ApiConfig.validateBaseUrl("http://localhost:8000/api/"))
        assertNull(ApiConfig.validateBaseUrl("http://10.0.2.2:8000/api/"))
    }

    @Test
    fun server_lain_wajib_https() {
        assertNotNull(ApiConfig.validateBaseUrl("http://nutridiet.example.com/api/"))
        assertNotNull(ApiConfig.validateBaseUrl("http://192.168.1.10:8000/api/"))
        assertNull(ApiConfig.validateBaseUrl("https://nutridiet.example.com/api/"))
    }

    @Test
    fun skema_selain_http_ditolak() {
        assertNotNull(ApiConfig.validateBaseUrl("ftp://127.0.0.1/api/"))
        assertNotNull(ApiConfig.validateBaseUrl("javascript:alert(1)"))
    }

    @Test
    fun masukan_kosong_atau_rusak_ditolak() {
        assertNotNull(ApiConfig.validateBaseUrl(""))
        assertNotNull(ApiConfig.validateBaseUrl("   "))
        assertNotNull(ApiConfig.validateBaseUrl("127.0.0.1:8000"))
    }
}
