package com.popupai.friend

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.net.URLEncoder
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    companion object { const val EXTRA_AI_COMMAND = "ai_command" }
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var apiKey: EditText
    private lateinit var model: EditText
    private lateinit var targetPackage: EditText
    private lateinit var roomText: EditText
    private lateinit var commandInput: EditText
    private lateinit var suggestion: EditText
    private lateinit var status: TextView
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val prefs = getSharedPreferences(PopUpAccessibilityService.PREFS, MODE_PRIVATE)
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(label("PopUp AI Friend"))
        content.addView(label("AI đề xuất câu trả lời. Bạn duyệt và tự gửi."))

        apiKey = edit("Gemini API Key", prefs.getString(PopUpAccessibilityService.KEY_API_KEY, "") ?: "")
        apiKey.inputType = 129
        content.addView(apiKey)
        model = edit("Model Gemini", prefs.getString(PopUpAccessibilityService.KEY_MODEL, "gemini-2.5-flash-lite") ?: "")
        content.addView(model)
        targetPackage = edit("Package PopUp", prefs.getString(PopUpAccessibilityService.KEY_TARGET_PACKAGE, PopUpAccessibilityService.DEFAULT_TARGET) ?: "")
        content.addView(targetPackage)

        content.addView(button("Lưu cấu hình") {
            prefs.edit().putString(PopUpAccessibilityService.KEY_API_KEY, apiKey.text.toString().trim())
                .putString(PopUpAccessibilityService.KEY_MODEL, model.text.toString().trim())
                .putString(PopUpAccessibilityService.KEY_TARGET_PACKAGE, targetPackage.text.toString().trim()).apply()
            status.text = "Đã lưu cấu hình."
        })
        content.addView(button("Bật quyền đọc nội dung PopUp") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        content.addView(label("Lệnh gọi AI (cú pháp !ai:)"))
        commandInput = edit("Ví dụ: !ai: trả lời lời chào một cách vui vẻ")
        content.addView(commandInput)
        content.addView(label("Nội dung phòng"))
        roomText = edit("Nội dung phòng sẽ xuất hiện ở đây",
            prefs.getString(PopUpAccessibilityService.KEY_LATEST_ROOM_TEXT, "") ?: "")
        roomText.minLines = 5
        roomText.gravity = Gravity.TOP
        content.addView(roomText)
        content.addView(button("Lấy nội dung mới nhất") {
            roomText.setText(prefs.getString(PopUpAccessibilityService.KEY_LATEST_ROOM_TEXT, "") ?: "")
            status.text = "Đã tải nội dung mới nhất."
        })
        content.addView(button("Tạo câu trả lời gợi ý bằng AI") { generateSuggestion() })
        content.addView(button("Nói bổ sung bằng giọng nói") { startSpeechInput() })

        content.addView(label("Câu trả lời AI đề xuất"))
        suggestion = edit("AI sẽ đề xuất câu trả lời ở đây")
        suggestion.minLines = 4
        suggestion.gravity = Gravity.TOP
        content.addView(suggestion)
        content.addView(button("Đọc câu trả lời") {
            val s = suggestion.text.toString().trim()
            if (s.isNotEmpty()) tts?.speak(s, TextToSpeech.QUEUE_FLUSH, null, "ai_reply")
        })
        content.addView(button("Sao chép câu trả lời để tự gửi") {
            val s = suggestion.text.toString()
            if (s.isNotBlank()) {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("AI suggestion", s))
                status.text = "Đã sao chép. Quay lại PopUp để tự dán và gửi."
            }
        })
        status = label("Trạng thái: sẵn sàng")
        content.addView(status)
        content.addView(label("Voice input chỉ nghe khi bạn chủ động bấm nút micro trong app này. Bản thử nghiệm không nghe âm thanh nội bộ của PopUp và không tự gửi tin nhắn."))
        setContentView(outer)
        handleAiCommand(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAiCommand(intent)
    }

    private fun handleAiCommand(intent: Intent?) {
        val command = intent?.getStringExtra(EXTRA_AI_COMMAND)?.trim().orEmpty()
        if (command.isNotBlank()) {
            commandInput.setText("!ai: $command")
            generateSuggestion()
            intent?.removeExtra(EXTRA_AI_COMMAND)
        }
    }

    private fun generateSuggestion() {
        val key = apiKey.text.toString().trim()
        val modelName = model.text.toString().trim().ifBlank { "gemini-2.5-flash-lite" }
        val room = roomText.text.toString().trim()
        val rawCommand = commandInput.text.toString().trim()
        val command = if (rawCommand.startsWith("!ai:", ignoreCase = true)) rawCommand.substringAfter(":").trim() else rawCommand
        if (key.isBlank()) { status.text = "Hãy nhập Gemini API Key."; return }
        if (room.isBlank()) { status.text = "Chưa có nội dung phòng. Mở PopUp và bật Accessibility trước."; return }
        status.text = "Đang tạo gợi ý..."
        val prompt = """
            Bạn là một người bạn trò chuyện tự nhiên trong phòng chat tiếng Việt.
            Hãy thực hiện yêu cầu của người dùng dưới đây, dựa trên ngữ cảnh phòng chat.
            Nếu yêu cầu là trả lời người khác, hãy đề xuất MỘT tin nhắn tự nhiên, đúng ngữ cảnh.
            Không máy móc, không bịa thông tin. Chỉ trả về nội dung có thể gửi vào phòng chat.
            Yêu cầu sau !ai: ${command.ifBlank { "Hãy đề xuất câu trả lời phù hợp nhất cho tin nhắn mới nhất." }}
            Nội dung phòng chat:
            $room
        """.trimIndent()
        executor.execute {
            try {
                val answer = callGemini(key, modelName, prompt)
                runOnUiThread {
                    suggestion.setText(answer)
                    status.text = "Đã có gợi ý. Hãy kiểm tra trước khi tự gửi."
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Lỗi AI: ${e.message ?: "không xác định"}" }
            }
        }
    }

    private fun callGemini(key: String, modelName: String, prompt: String): String {
        val safeModel = URLEncoder.encode(modelName, "UTF-8")
        val safeKey = URLEncoder.encode(key, "UTF-8")
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent?key=$safeKey")
        val c = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("temperature", 0.8).put("maxOutputTokens", 180))
        c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        c.disconnect()
        if (code !in 200..299) {
            val message = try {
                JSONObject(response).getJSONObject("error").optString("message", response)
            } catch (_: Exception) { response }
            throw IllegalStateException("HTTP $code: $message")
        }
        val json = JSONObject(response)
        val candidates = json.optJSONArray("candidates")
            ?: throw IllegalStateException("AI không trả về câu trả lời. Kiểm tra model hoặc API key.")
        if (candidates.length() == 0) throw IllegalStateException("AI trả về kết quả rỗng.")
        val parts = candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return (0 until parts.length()).mapNotNull { parts.optJSONObject(it)?.optString("text") }
            .joinToString("\n").trim().ifBlank { throw IllegalStateException("AI trả về nội dung rỗng.") }
    }

    private fun startSpeechInput() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Thiết bị không hỗ trợ nhận dạng giọng nói."; return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            status.text = "Cấp quyền micro rồi bấm lại."; return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { status.text = "Đang nghe bạn nói..." }
            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) {
                    roomText.append("\n\nTôi bổ sung: $spoken")
                    status.text = "Đã nhận giọng nói. Hãy tạo gợi ý."
                }
            }
            override fun onError(error: Int) { status.text = "Lỗi nhận dạng giọng nói: $error" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Hãy nói điều bạn muốn AI biết")
        }
        recognizer?.startListening(intent)
    }

    private fun edit(h: String, v: String = "") = EditText(this).apply {
        hint = h; setText(v); textSize = 15f; setPadding(14, 10, 14, 10)
        layoutParams = LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8 }
    }
    private fun label(s: String) = TextView(this).apply { text = s; textSize = 15f; setPadding(0, 10, 0, 8) }
    private fun button(s: String, action: () -> Unit) = Button(this).apply {
        text = s; setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 5 }
    }
    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) tts?.language = Locale("vi", "VN")
    }
    override fun onDestroy() {
        recognizer?.destroy(); tts?.shutdown(); executor.shutdown()
        super.onDestroy()
    }
}
