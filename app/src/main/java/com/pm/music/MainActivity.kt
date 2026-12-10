package com.pm.music

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.media.MediaPlayer
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val bg = Color.rgb(8, 15, 35)
    private val panel = Color.rgb(18, 30, 61)
    private val blue = Color.rgb(48, 116, 255)
    private val cyan = Color.rgb(75, 211, 255)
    private var player: MediaPlayer? = null
    private var currentTitle = "Ничего не играет"
    private lateinit var content: LinearLayout
    private lateinit var nowPlaying: TextView
    private lateinit var search: EditText
    private val favorites = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        buildScreen()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(20, 22, 20, 12)
        }
        val brand = TextView(this).apply {
            text = "PM  ♪"
            textSize = 30f
            setTextColor(cyan)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(brand)
        val subtitle = TextView(this).apply {
            text = "ТВОЯ МУЗЫКА — ТВОИ ПРАВИЛА"
            textSize = 10f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 18)
        }
        root.addView(subtitle)
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.addView(actionButton("Онлайн-каталог") { showCatalog() }, LinearLayout.LayoutParams(0, -2, 1f))
        tabs.addView(actionButton("Мои файлы") { openLocal() }, LinearLayout.LayoutParams(0, -2, 1f))
        tabs.addView(actionButton("Избранное") { showFavorites() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(tabs)
        nowPlaying = TextView(this).apply {
            text = currentTitle
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor(panel)
            setPadding(14, 14, 14, 14)
        }
        val np = LinearLayout.LayoutParams(-1, -2)
        np.topMargin = 18
        root.addView(nowPlaying, np)
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER }
        controls.addView(actionButton("▶ / ❚❚") { togglePlayback() })
        controls.addView(actionButton("Остановить") { stopPlayback() })
        root.addView(controls)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        showHome()
    }

    private fun actionButton(label: String, click: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(blue)
            setOnClickListener { click() }
        }

    private fun showHome() {
        content.removeAllViews()
        addHeading("Привет! Это PM")
        addText("Слушай музыку с телефона или ищи свободно распространяемые записи в онлайн-каталоге.")
        addTile("☁ Онлайн-каталог", "Поиск аудио с открытой лицензией") { showCatalog() }
        addTile("♫ Музыка на устройстве", "Открыть MP3, FLAC, WAV и другие файлы") { openLocal() }
        addTile("♡ Избранное", "Треки, которые ты отметил") { showFavorites() }
    }

    private fun showCatalog() {
        content.removeAllViews()
        addHeading("Онлайн-каталог")
        addText("Поиск по Internet Archive. Доступность воспроизведения зависит от лицензии и формата записи.")
        search = EditText(this).apply {
            hint = "Название трека или исполнитель"
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            setSingleLine(true)
            setPadding(12, 8, 12, 8)
            setBackgroundColor(panel)
        }
        content.addView(search, LinearLayout.LayoutParams(-1, -2))
        content.addView(actionButton("Найти музыку") { searchArchive(search.text.toString()) })
        addText("Попробуй: jazz, ambient, rock, electronic")
    }

    private fun searchArchive(query: String) {
        if (query.isBlank()) { toast("Введи название или исполнителя"); return }
        addText("Ищу записи…")
        thread {
            try {
                val q = URLEncoder.encode("($query) AND mediatype:audio", "UTF-8")
                val url = URL("https://archive.org/advancedsearch.php?q=$q&fl[]=identifier&fl[]=title&fl[]=creator&rows=20&page=1&output=json")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 12000
                conn.readTimeout = 15000
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                val docs = JSONObject(response).getJSONObject("response").getJSONArray("docs")
                val results = mutableListOf<Triple<String,String,String>>()
                for (i in 0 until docs.length()) {
                    val item = docs.getJSONObject(i)
                    val id = item.optString("identifier")
                    val title = item.optString("title", id)
                    val creator = item.optString("creator", "Internet Archive")
                    if (id.isNotBlank()) results.add(Triple(id, title, creator))
                }
                runOnUiThread {
                    content.removeAllViews()
                    addHeading("Результаты поиска")
                    if (results.isEmpty()) addText("Ничего не найдено. Попробуй другой запрос.")
                    results.forEach { (id, title, creator) ->
                        addTile(title, creator) {
                            loadArchiveTrack(id, title)
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Не удалось загрузить каталог. Проверь интернет.") }
            }
        }
    }

    private fun loadArchiveTrack(identifier: String, title: String) {
        thread {
            try {
                val url = URL("https://archive.org/metadata/$identifier")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 12000
                conn.readTimeout = 15000
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val files = json.optJSONArray("files")
                var audioUrl: String? = null
                if (files != null) {
                    for (i in 0 until files.length()) {
                        val f = files.getJSONObject(i)
                        val name = f.optString("name")
                        val format = f.optString("format").lowercase()
                        if ((name.endsWith(".mp3", true) || format.contains("mp3")) &&
                            !name.contains("__ia_thumb") && f.optString("source") != "metadata") {
                            audioUrl = "https://archive.org/download/$identifier/" +
                                name.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
                            break
                        }
                    }
                }
                runOnUiThread {
                    if (audioUrl == null) toast("Для этой записи не найден MP3-файл")
                    else playUrl(audioUrl!!, title)
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Не удалось открыть запись") }
            }
        }
    }

    private fun playUrl(url: String, title: String) {
        stopPlayback()
        currentTitle = title
        nowPlaying.text = "Загружаю: $title"
        thread {
            try {
                val mp = MediaPlayer()
                mp.setDataSource(url)
                mp.setOnPreparedListener {
                    it.start()
                    runOnUiThread { nowPlaying.text = "Сейчас играет: $title" }
                }
                mp.setOnErrorListener { _, _, _ ->
                    runOnUiThread { toast("Не удалось воспроизвести этот файл") }
                    true
                }
                mp.prepareAsync()
                player = mp
            } catch (e: Exception) {
                runOnUiThread { toast("Ошибка воспроизведения") }
            }
        }
    }

    private fun openLocal() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        startActivityForResult(intent, 41)
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            stopPlayback()
            val name = uri.lastPathSegment ?: "Локальный трек"
            currentTitle = name
            try {
                player = MediaPlayer().apply {
                    setDataSource(this@MainActivity, uri)
                    setOnPreparedListener { it.start(); nowPlaying.text = "Сейчас играет: $name" }
                    setOnErrorListener { _, _, _ -> toast("Формат файла не поддерживается"); true }
                    prepareAsync()
                }
                nowPlaying.text = "Загружаю: $name"
            } catch (e: Exception) { toast("Не удалось открыть файл") }
        }
    }

    private fun togglePlayback() {
        val p = player
        if (p == null) { toast("Сначала выбери музыку"); return }
        try {
            if (p.isPlaying) p.pause() else p.start()
        } catch (_: Exception) { toast("Плеер ещё загружает трек") }
    }

    private fun stopPlayback() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        if (::nowPlaying.isInitialized) nowPlaying.text = currentTitle
    }

    private fun showFavorites() {
        content.removeAllViews()
        addHeading("Избранное")
        if (favorites.isEmpty()) addText("Пока пусто. Добавление треков в избранное появится в следующем обновлении.")
        else favorites.forEach { addText(it) }
    }

    private fun addHeading(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, 16, 0, 8)
        })
    }

    private fun addText(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(Color.LTGRAY)
            setPadding(0, 6, 0, 10)
        })
    }

    private fun addTile(title: String, detail: String, click: () -> Unit) {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 12)
            setBackgroundColor(panel)
            setOnClickListener { click() }
        }
        tile.addView(TextView(this).apply {
            text = title
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        tile.addView(TextView(this).apply {
            text = detail
            textSize = 12f
            setTextColor(cyan)
            setPadding(0, 4, 0, 0)
        })
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, 8, 0, 4)
        content.addView(tile, lp)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }
}
