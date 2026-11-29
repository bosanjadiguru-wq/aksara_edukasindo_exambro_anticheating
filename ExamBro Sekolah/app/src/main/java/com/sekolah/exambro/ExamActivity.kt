package com.sekolah.exambro

import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.webkit.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class ExamActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var lockOverlay: LinearLayout
    private lateinit var etUnlockPin: EditText
    private lateinit var btnUnlock: Button

    private var namaSiswa = ""
    private var nomorUjian = ""
    private var mapel = ""
    private var pinPengawas = "998877"
    private var isExamActive = true
    private var isDialogShowing = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. ANTI-SCREENSHOT & REKAM LAYAR + LAYAR TETAP MENYALA
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContentView(R.layout.activity_exam)

        namaSiswa = intent.getStringExtra("NAMA") ?: "-"
        nomorUjian = intent.getStringExtra("NOMOR_UJIAN") ?: "-"
        mapel = intent.getStringExtra("MAPEL") ?: "Ujian"
        pinPengawas = intent.getStringExtra("PIN_PENGAWAS") ?: "998877"
        val linkGForm = intent.getStringExtra("LINK_GFORM") ?: ""

        findViewById<TextView>(R.id.tvExamTitle).text = mapel
        findViewById<TextView>(R.id.tvStudentInfo).text = "$namaSiswa ($nomorUjian)"

        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        lockOverlay = findViewById(R.id.lockOverlay)
        etUnlockPin = findViewById(R.id.etUnlockPin)
        btnUnlock = findViewById(R.id.btnUnlock)

        // Konfigurasi WebView untuk Google Form
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                // Pastikan semua link tetap terbuka di dalam aplikasi, bukan pindah ke Chrome
                return false
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
                progressBar.progress = newProgress
            }
        }

        webView.loadUrl(linkGForm)

        findViewById<Button>(R.id.btnReloadWeb).setOnClickListener { webView.reload() }
        findViewById<Button>(R.id.btnExitExam).setOnClickListener { showExitPinDialog() }

        btnUnlock.setOnClickListener {
            val input = etUnlockPin.text.toString().trim()
            if (input == pinPengawas) {
                etUnlockPin.text.clear()
                lockOverlay.visibility = View.GONE
                tryStartLockTask()
            } else {
                Toast.makeText(this, "PIN Pengawas salah!", Toast.LENGTH_SHORT).show()
            }
        }

        // 2. MATIKAN TOMBOL BACK
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                Toast.makeText(this@ExamActivity, "Tombol Kembali dinonaktifkan selama ujian.", Toast.LENGTH_SHORT).show()
            }
        })

        // 3. AKTIFKAN SCREEN PINNING (LOCK TASK MODE)
        tryStartLockTask()
    }

    private fun tryStartLockTask() {
        try {
            startLockTask()
        } catch (_: Exception) {
            // Beberapa perangkat mungkin menolak jika belum diizinkan user
        }
    }

    // 4. DETEKSI KELUAR / PINDAH APLIKASI / SPLIT SCREEN
    override fun onPause() {
        super.onPause()
        if (isExamActive && !isDialogShowing) {
            triggerViolation("Keluar / Pindah Aplikasi")
        }
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean) {
        super.onMultiWindowModeChanged(isInMultiWindowMode)
        if (isInMultiWindowMode && isExamActive) {
            triggerViolation("Mencoba Split Screen")
        }
    }

    private fun triggerViolation(reason: String) {
        lockOverlay.visibility = View.VISIBLE
        sendViolationLog(reason)
    }

    private fun sendViolationLog(reason: String) {
        thread {
            try {
                val url = URL(MainActivity.WEB_APP_URL)
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")

                val payload = JSONObject().apply {
                    put("nama", namaSiswa)
                    put("nomorUjian", nomorUjian)
                    put("mapel", mapel)
                    put("pelanggaran", reason)
                }

                OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
                conn.responseCode
            } catch (_: Exception) { }
        }
    }

    private fun showExitPinDialog() {
        isDialogShowing = true
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "Masukkan PIN Pengawas"
        }

        AlertDialog.Builder(this)
            .setTitle("Keluar dari Ujian")
            .setMessage("Pastikan Anda sudah menekan tombol KIRIM (Submit) pada Google Form sebelum keluar.")
            .setView(input)
            .setPositiveButton("Keluar") { _, _ ->
                isDialogShowing = false
                if (input.text.toString().trim() == pinPengawas) {
                    isExamActive = false
                    try { stopLockTask() } catch (_: Exception) {}
                    finish()
                } else {
                    Toast.makeText(this, "PIN Pengawas salah!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal") { _, _ -> isDialogShowing = false }
            .setOnCancelListener { isDialogShowing = false }
            .show()
    }
}
