import io

# ---------------------------------------------------------------- manifest entry
p = r'app/src/main/AndroidManifest.xml'
s = io.open(p, encoding='utf-8').read()
if 'OtpActivity' not in s:
    s = s.replace(
        '        <activity\n            android:name=".RegisterActivity"',
        '        <activity\n            android:name=".OtpActivity"\n'
        '            android:screenOrientation="portrait"\n'
        '            android:exported="false" />\n'
        '        <activity\n            android:name=".RegisterActivity"',
        1,
    )
    io.open(p, 'w', encoding='utf-8').write(s)
    print('manifest: OtpActivity registered')

# ------------------------------------------------------- register -> OTP screen
p = r'app/src/main/java/com/example/nutridietapp/RegisterActivity.kt'
s = io.open(p, encoding='utf-8').read()

start = s.index('            // Registers against POST /api/register so the account really exists in the')
end = s.index('    private fun toast(message: String) {')
new_body = '''            // Step 1: ask the backend to mail a 6 digit code, then verify it on the next
            // screen. The account is only created after the e-mail is proven.
            btnSubmit.text = "Mengirim kode..."
            btnSubmit.isEnabled = false
            Thread {
                val result = NutridietApi.requestOtp(this, email, OtpActivity.PURPOSE_REGISTER)
                runOnUiThread {
                    btnSubmit.text = "Daftar Sekarang"
                    btnSubmit.isEnabled = true
                    result.onSuccess {
                        // The password is carried to the OTP screen, which finishes the sign-up.
                        startActivity(
                            android.content.Intent(this, OtpActivity::class.java).apply {
                                putExtra(OtpActivity.EXTRA_EMAIL, email)
                                putExtra(OtpActivity.EXTRA_NAME, name)
                                putExtra(OtpActivity.EXTRA_PASSWORD, password)
                                putExtra(
                                    OtpActivity.EXTRA_GOAL,
                                    when (selectedGoal) {
                                        "bulk" -> "healthy_bulk"
                                        "maintenance" -> "maintenance"
                                        else -> "weight_loss"
                                    }
                                )
                                putExtra(OtpActivity.EXTRA_PURPOSE, OtpActivity.PURPOSE_REGISTER)
                            }
                        )
                    }.onFailure { error ->
                        Toast.makeText(this, error.message ?: "Gagal mengirim kode", Toast.LENGTH_LONG)
                            .show()
                    }
                }
            }.start()
        }
    }

'''
s = s[:start] + new_body + s[end:]
io.open(p, 'w', encoding='utf-8').write(s)
print('RegisterActivity: sends OTP then opens verification')

# ------------------------------------------------- login: forgot password -> OTP
p = r'app/src/main/java/com/example/nutridietapp/LoginActivity.kt'
s = io.open(p, encoding='utf-8').read()

old_forgot = s[s.index('    private fun setupForgotPassword() {'):s.index('    private fun setupRegisterLink() {')]
new_forgot = '''    /**
     * "Lupa kata sandi?" now really resets the password: the backend mails a code, the
     * user verifies it, and then picks a new password.
     */
    private fun setupForgotPassword() {
        findViewById<TextView>(R.id.btnForgotPassword).setOnClickListener {
            val input = EditText(this).apply {
                hint = "nama@email.com"
                inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                setText(emailInput.text.toString().trim())
                setSelection(text.length)
            }
            val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Atur ulang kata sandi")
                .setMessage("Masukkan email akunmu. Kami akan mengirim kode verifikasi.")
                .setView(input)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Kirim kode", null)
                .create()

            dialog.setOnShowListener {
                dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener {
                        val email = input.text.toString().trim()
                        if (email.isBlank()) {
                            input.error = "Email wajib diisi"
                            return@setOnClickListener
                        }
                        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                            .isEnabled = false
                        Thread {
                            val result = NutridietApi.requestOtp(this, email, OtpActivity.PURPOSE_RESET)
                            runOnUiThread {
                                result.onSuccess {
                                    dialog.dismiss()
                                    Toast.makeText(
                                        this, "Kode dikirim ke $email", Toast.LENGTH_SHORT
                                    ).show()
                                    startActivity(
                                        Intent(this, OtpActivity::class.java).apply {
                                            putExtra(OtpActivity.EXTRA_EMAIL, email)
                                            putExtra(
                                                OtpActivity.EXTRA_PURPOSE, OtpActivity.PURPOSE_RESET
                                            )
                                        }
                                    )
                                }.onFailure { error ->
                                    dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                                        .isEnabled = true
                                    Toast.makeText(
                                        this, error.message ?: "Gagal mengirim kode",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }.start()
                    }
            }
            dialog.show()
        }
    }

'''
s = s.replace(old_forgot, new_forgot, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('LoginActivity: forgot-password wired to OTP')

# ---------------------------------------------- profile logout really logs out
p = r'app/src/main/java/com/example/nutridietapp/ProfileActivity.kt'
s = io.open(p, encoding='utf-8').read()

old_logout = s[s.index('        findViewById<Button>(R.id.logoutBtn).setOnClickListener {'):]
end_marker = '\n    }\n'
# replace the whole confirm dialog body with a real logout
old_block_start = s.index('        findViewById<Button>(R.id.logoutBtn).setOnClickListener {')
old_block_end = s.index('    }\n\n', old_block_start) + len('    }\n')
new_logout = '''        findViewById<Button>(R.id.logoutBtn).setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Keluar dari akun?")
                .setMessage("Catatanmu tetap tersimpan di perangkat ini.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Keluar") { _, _ -> performLogout() }
                .show()
        }
    }

    /** Ends the session on the server too, so the token cannot be reused. */
    private fun performLogout() {
        Thread {
            NutridietApi.logout(this)
            runOnUiThread {
                ApiConfig.clearSession(this)
                android.widget.Toast.makeText(
                    this, "Kamu sudah keluar", android.widget.Toast.LENGTH_SHORT
                ).show()
                startActivity(android.content.Intent(this, LoginActivity::class.java))
                finish()
            }
        }.start()
    }
'''
s = s[:old_block_start] + new_logout + s[old_block_end:]

if 'import com.example.nutridietapp.data.api.NutridietApi' not in s:
    s = s.replace(
        'import com.example.nutridietapp.data.api.ApiConfig',
        'import com.example.nutridietapp.data.api.ApiConfig\nimport com.example.nutridietapp.data.api.NutridietApi',
        1,
    )
io.open(p, 'w', encoding='utf-8').write(s)
print('ProfileActivity: logout now ends the session')
