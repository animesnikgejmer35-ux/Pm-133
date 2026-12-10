package com.pm.music

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int = 20): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun gradient(a: Int, b: Int, radius: Int = 26): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a, b)).apply {
            cornerRadius = dp(radius).toFloat()
        }

    private fun animateIn(view: View) {
        view.alpha = 0f
        view.translationY = dp(12).toFloat()
        view.animate().alpha(1f).translationY(0f).setDuration(320).start()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(20), dp(18), dp(20), dp(12))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "PM"
            textSize = 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            letterSpacing = .04f
        }
        top.addView(brand)
        val mark = TextView(this).apply {
            text = "  ●"
            textSize = 12f
            setTextColor(cyan)
        }
        top.addView(mark)
        val spacer = View(this)
        top.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        val alpha = TextView(this).apply {
            text = "CLOSED ALPHA"
            textSize = 9f
            letterSpacing = .08f
            setTextColor(cyan)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = rounded(Color.rgb(17, 54, 83), 30)
        }
        top.addView(alpha)
        root.addView(top)
        val subtitle = TextView(this).apply {
            text = "ТВОЯ МУЗЫКА. ТВОЁ ПРОСТРАНСТВО."
            textSize = 9f
            letterSpacing = .12f
            setTextColor(Color.rgb(133, 157, 196))
            setPadding(0, dp(3), 0, dp(18))
        }
        root.addView(subtitle)

        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(Color.rgb(14, 25, 51), 18)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val tabButtons = listOf(
            actionButton("Обзор") { showHome() },
            actionButton("Каталог") { showCatalog() },
            actionButton("Файлы") { openLocal() }
        )
        tabButtons.forEachIndexed { index, button ->
            button.background = if (index == 0) rounded(Color.rgb(39, 91, 190), 14) else rounded(Color.TRANSPARENT, 14)
            button.textSize = 11f
            val lp = LinearLayout.LayoutParams(0, dp(42), 1f)
            lp.setMargins(dp(2), 0, dp(2), 0)
            tabs.addView(button, lp)
        }
        root.addView(tabs)

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(16))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(content)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val playerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = gradient(Color.rgb(24, 47, 91), Color.rgb(19, 30, 65), 22)
        }
        val playerTop = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val cover = TextView(this).apply {
            text = "♫"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = gradient(Color.rgb(44, 131, 224), Color.rgb(113, 73, 203), 15)
        }
        playerTop.addView(cover, LinearLayout.LayoutParams(dp(48), dp(48)))
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        info.addView(TextView(this).apply {
            text = "СЕЙЧАС ИГРАЕТ"
            textSize = 8f
            letterSpacing = .12f
            setTextColor(cyan)
        })
        nowPlaying = TextView(this).apply {
            text = currentTitle
            textSize = 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        info.addView(nowPlaying)
        playerTop.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        playerTop.addView(actionButton("Ⅱ") { togglePlayback() }.apply {
            textSize = 18f
            background = rounded(Color.rgb(48, 116, 255), 50)
            minWidth = dp(46)
            minHeight = dp(46)
        })
        playerCard.addView(playerTop)
        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        val progress = View(this).apply { background = rounded(Color.rgb(65, 92, 139), 5) }
        controls.addView(progress, LinearLayout.LayoutParams(0, dp(3), 1f))
        val stop = actionButton("■") { stopPlayback() }.apply {
            textSize = 13f
            background = rounded(Color.TRANSPARENT, 12)
            setTextColor(Color.rgb(180, 199, 230))
        }
        controls.addView(stop)
        playerCard.addView(controls)
        val playerLp = LinearLayout.LayoutParams(-1, -2)
        playerLp.topMargin = dp(8)
        root.addView(playerCard, playerLp)
        setContentView(root)
        showHome()
    }

    private fun actionButton(label: String, click: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            stateListAnimator = null
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(35, 75, 145), 14)
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener {
                animate().scaleX(.96f).scaleY(.96f).setDuration(80).withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                }.start()
                click()
            }
        }

    private fun showHome() {
        content.removeAllViews()
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(20))
            background = gradient(Color.rgb(34, 91, 174), Color.rgb(91, 61, 166), 26)
        }
        hero.addView(TextView(this).apply {
            text = "PM MUSIC"
            textSize = 9f
            letterSpacing = .18f
            setTextColor(Color.rgb(207, 228, 255))
        })
        hero.addView(TextView(this).apply {
            text = "Звук твоего\nнастроения."
            textSize = 29f
            setLineSpacing(dp(1).toFloat(), 1.0f)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(10), 0, dp(8))
        })
        hero.addView(TextView(this).apply {
            text = "Открой каталог или включи музыку с устройства."
            textSize = 12f
            setTextColor(Color.rgb(225, 233, 255))
        })
        val heroLp = LinearLayout.LayoutParams(-1, -2)
        heroLp.setMargins(0, dp(14), 0, dp(20))
        content.addView(hero, heroLp)
        animateIn(hero)

        sectionTitle("ТВОЯ МУЗЫКА")
        addTile("Онлайн-каталог", "Исследуй аудио из открытых источников", Color.rgb(25, 75, 123)) { showCatalog() }
        addTile("Мои файлы", "Слушай музыку, сохранённую на устройстве", Color.rgb(65, 57, 123)) { openLocal() }
        addTile("Избранное", "Треки, к которым хочется вернуться", Color.rgb(31, 91, 105)) { showFavorites() }
        sectionTitle("PM ALPHA")
        addText("Это ранняя версия PM. Мы постепенно добавляем аккаунты, синхронизацию и функции для артистов.")
    }

    private fun sectionTitle(label: String) {
        content.addView(TextView(this).apply {
            text = label
            textSize = 9f
            letterSpacing = .14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(128, 157, 202))
            setPadding(dp(2), dp(8), 0, dp(4))
        })
    }

    private fun showCatalog() {
        content.removeAllViews()
        addHeading("Открой свою волну")
        addText("Больше открытой музыки: ищи по названию, исполнителю или выбери жанр.")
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
        sectionTitle("ЖАНРЫ И НАСТРОЕНИЯ")
        val genres = listOf("Jazz", "Rock", "Electronic", "Hip hop", "Ambient", "Classical", "Soul", "Indie", "Blues", "Lo-fi", "Folk", "Punk")
        genres.chunked(3).forEach { group ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { genre ->
                val b = actionButton(genre) { search.setText(genre); searchArchive(genre) }
                val lp = LinearLayout.LayoutParams(0, dp(42), 1f)
                lp.setMargins(dp(3), dp(3), dp(3), dp(3))
                row.addView(b, lp)
            }
            content.addView(row)
        }
        addText("Каталог показывает открытые аудиозаписи. Условия использования зависят от конкретного релиза.")
    }

    private fun searchArchive(query: String) {
        if (query.isBlank()) { toast("Введи название или исполнителя"); return }
        addText("Ищу записи…")
        thread {
            try {
                val q = URLEncoder.encode("($query) AND mediatype:audio", "UTF-8")
                val url = URL("https://archive.org/advancedsearch.php?q=$q&fl[]=identifier&fl[]=title&fl[]=creator&rows=60&page=1&output=json")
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
                        addTile(title, creator) { showTrackCard(id, title, creator) }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Не удалось загрузить каталог. Проверь интернет.") }
            }
        }
    }


    private fun showTrackCard(identifier: String, title: String, artist: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(14))
            background = rounded(Color.rgb(10, 19, 42), 24)
        }
        val palette = kotlin.math.abs(title.hashCode())
        val first = Color.rgb(35 + palette % 45, 70 + palette % 55, 125 + palette % 80)
        val second = Color.rgb(65 + palette % 90, 45 + palette % 65, 115 + palette % 90)
        val cover = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = gradient(first, second, 22)
            setPadding(dp(12), dp(24), dp(12), dp(24))
        }
        cover.addView(TextView(this).apply { text = "PM  /  RELEASE"; textSize = 9f; letterSpacing = .16f; setTextColor(Color.WHITE) })
        cover.addView(TextView(this).apply { text = "♫"; textSize = 66f; gravity = Gravity.CENTER; setTextColor(Color.WHITE) })
        cover.addView(TextView(this).apply { text = artist.uppercase(); textSize = 10f; letterSpacing = .12f; setTextColor(Color.WHITE) })
        box.addView(cover, LinearLayout.LayoutParams(-1, dp(190)))
        box.addView(TextView(this).apply { text = title; textSize = 21f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); setPadding(0, dp(14), 0, dp(2)) })
        box.addView(TextView(this).apply { text = artist; textSize = 13f; setTextColor(Color.rgb(155, 179, 218)) })
        val play = actionButton("▶  Слушать") { loadArchiveTrack(identifier, title) }
        play.background = gradient(Color.rgb(34, 128, 237), Color.rgb(91, 73, 198), 18)
        val playLp = LinearLayout.LayoutParams(-1, dp(46)); playLp.topMargin = dp(14); box.addView(play, playLp)
        box.addView(TextView(this).apply { text = "ГРОМКОСТЬ"; textSize = 9f; letterSpacing = .14f; setTextColor(cyan); setPadding(0, dp(12), 0, 0) })
        val volume = SeekBar(this).apply {
            max = 100; progress = 75
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    val v = value.coerceAtLeast(0) / 100f
                    try { player?.setVolume(v, v) } catch (_: Exception) {}
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        box.addView(volume)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val fav = actionButton(if (favorites.contains(identifier)) "♥ В избранном" else "♡ В избранное") {}
        fav.setOnClickListener {
            if (favorites.contains(identifier)) favorites.remove(identifier) else favorites.add(identifier)
            fav.text = if (favorites.contains(identifier)) "♥ В избранном" else "♡ В избранное"
        }
        val lyrics = actionButton("Текст · Genius") {
            val query = URLEncoder.encode(title + " " + artist, "UTF-8")
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://genius.com/search?q=" + query)))
        }
        val left = LinearLayout.LayoutParams(0, dp(44), 1f); left.setMargins(0, dp(8), dp(4), 0)
        val right = LinearLayout.LayoutParams(0, dp(44), 1f); right.setMargins(dp(4), dp(8), 0, 0)
        actions.addView(fav, left); actions.addView(lyrics, right); box.addView(actions)
        val dialog = android.app.AlertDialog.Builder(this).setView(box).create()
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * .92).toInt(), -2)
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
        if (favorites.isEmpty()) addText("Пока пусто. Добавляй треки через карточку композиции.")
        else favorites.forEach { id -> addTile(id, "Сохранённый трек") { showTrackCard(id, id, "Internet Archive") } }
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

    private fun addTile(title: String, detail: String, tint: Int = panel, click: () -> Unit) {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(Color.rgb(17, 30, 59), 19)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                animate().alpha(.86f).setDuration(70).withEndAction {
                    animate().alpha(1f).setDuration(110).start()
                }.start()
                click()
            }
        }
        val icon = TextView(this).apply {
            text = when {
                title.contains("каталог", true) -> "♫"
                title.contains("файл", true) -> "▤"
                title.contains("избран", true) -> "♡"
                else -> "♪"
            }
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(tint, 14)
        }
        tile.addView(icon, LinearLayout.LayoutParams(dp(48), dp(48)))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), 0, dp(8), 0)
        }
        texts.addView(TextView(this).apply {
            text = title
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        texts.addView(TextView(this).apply {
            text = detail
            textSize = 11f
            setTextColor(Color.rgb(151, 174, 211))
            setPadding(0, dp(3), 0, 0)
        })
        tile.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        tile.addView(TextView(this).apply {
            text = "›"
            textSize = 25f
            setTextColor(Color.rgb(124, 160, 220))
        })
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, dp(6), 0, dp(6))
        content.addView(tile, lp)
        animateIn(tile)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }
}
