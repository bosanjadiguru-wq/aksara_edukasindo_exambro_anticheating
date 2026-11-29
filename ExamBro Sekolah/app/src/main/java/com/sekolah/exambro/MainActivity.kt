package com.sekolah.exambro

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

data class ExamItem(
    val id: String,
    val mapel: String,
    val kelas: String,
    val hariTanggal: String,
    val guru: String,
    val token: String,
    val pinPengawas: String,
    val linkGForm: String
)

class MainActivity : AppCompatActivity() {

    companion object {
        // URL Web App Google Apps Script Anda
        const val WEB_APP_URL = "https://script.google.com/macros/s/AKfycbw-7QY3evFSDgshgj6ZfoZDNHajOUfnOILhhUs0u5acO2YmPJ3v9QurqFzkbuWM8kiRcg/exec"
    }

    private lateinit var etNama: EditText
    private lateinit var etNomorUjian: EditText
    private lateinit var etToken: EditText
    private lateinit var spinnerMapel: Spinner
    private lateinit var tvInfoUjian: TextView
    private lateinit var btnRefresh: Button
    private lateinit var btnMulai: Button

    private val examList = mutableListOf<ExamItem>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Anti-screenshot sejak halaman depan
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        setContentView(R.layout.activity_main)

        etNama = findViewById(R.id.etNama)
        etNomorUjian = findViewById(R.id.etNomorUjian)
        etToken = findViewById(R.id.etToken)
        spinnerMapel = findViewById(R.id.spinnerMapel)
        tvInfoUjian = findViewById(R.id.tvInfoUjian)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnMulai = findViewById(R.id.btnMulai)

        btnRefresh.setOnClickListener { fetchExams() }

        spinnerMapel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position in examList.indices) {
                    val ex = examList[position]
                    val tokenInfo = if (ex.token.isBlank()) "Tanpa Token" else "Wajib Token"
                    tvInfoUjian.text = "Jadwal: ${ex.hariTanggal} | Guru: ${ex.guru} | $tokenInfo"
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnMulai.setOnClickListener { startSelectedExam() }

        fetchExams()
    }

    private fun fetchExams() {
        tvInfoUjian.text = "Sedang memuat daftar ujian dari server..."
        btnMulai.isEnabled = false

        thread {
            try {
                val url = URL("$WEB_APP_URL?action=getExams")
                val conn = url.openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.connectTimeout = 15000
                conn.readTimeout = 15000

                val response = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)
                val arr = json.getJSONArray("data")

                val temp = mutableListOf<ExamItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    temp.add(
                        ExamItem(
                            id = o.optString("id"),
                            mapel = o.optString("mapel"),
                            kelas = o.optString("kelas"),
                            hariTanggal = o.optString("hariTanggal"),
                            guru = o.optString("guru"),
                            token = o.optString("token"),
                            pinPengawas = o.optString("pinPengawas", "998877"),
                            linkGForm = o.optString("linkGForm")
                        )
                    )
                }

                runOnUiThread {
                    examList.clear()
                    examList.addAll(temp)
                    if (examList.isEmpty()) {
                        tvInfoUjian.text = "Belum ada ujian AKTIF saat ini."
                        spinnerMapel.adapter = null
                    } else {
                        val labels = examList.map { "${it.mapel} (${it.kelas})" }
                        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
                        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                        spinnerMapel.adapter = adapter
                        btnMulai.isEnabled = true
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvInfoUjian.text = "Gagal memuat data. Pastikan internet aktif, lalu tekan Muat Ulang."
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun startSelectedExam() {
        val nama = etNama.text.toString().trim()
        val nomor = etNomorUjian.text.toString().trim()
        val tokenInput = etToken.text.toString().trim()

        if (nama.isEmpty() || nomor.isEmpty()) {
            Toast.makeText(this, "Nama dan Nomor Ujian wajib diisi!", Toast.LENGTH_SHORT).show()
            return
        }

        val pos = spinnerMapel.selectedItemPosition
        if (pos !in examList.indices) {
            Toast.makeText(this, "Pilih mata pelajaran terlebih dahulu!", Toast.LENGTH_SHORT).show()
            return
        }

        val exam = examList[pos]
        if (exam.token.isNotBlank() && !exam.token.equals(tokenInput, ignoreCase = true)) {
            Toast.makeText(this, "Token ujian salah!", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(this, ExamActivity::class.java).apply {
            putExtra("NAMA", nama)
            putExtra("NOMOR_UJIAN", nomor)
            putExtra("MAPEL", "${exam.mapel} (${exam.kelas})")
            putExtra("LINK_GFORM", exam.linkGForm)
            putExtra("PIN_PENGAWAS", exam.pinPengawas)
        }
        startActivity(intent)
    }
}
