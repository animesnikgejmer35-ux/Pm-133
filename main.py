import sys, json
from pathlib import Path
from PySide6.QtCore import Qt, QUrl, QThread, Signal, QPropertyAnimation, QEasingCurve
from urllib.parse import urlencode, quote
from urllib.request import Request, urlopen
from PySide6.QtGui import QFont, QAction
from PySide6.QtWidgets import *
from PySide6.QtMultimedia import QMediaPlayer, QAudioOutput

DATA = Path.home() / ".pm_player"
DB = DATA / "library.json"
STYLE = """
QMainWindow,QWidget#root{background:#080e1b;color:#f1f6ff;font-family:'Segoe UI';}
QFrame#side{background:#0b1424;border-right:1px solid #20314b;}
QFrame#hero{background:qlineargradient(x1:0,y1:0,x2:1,y2:1,stop:0 #15548c,stop:.55 #293d78,stop:1 #603a82);border-radius:18px;}
QFrame#player,QFrame#panel{background:#111d30;border:1px solid #263d5c;border-radius:15px;}
QLabel#brand{font-size:22pt;font-weight:900;color:#6bc4ff;}
QLabel#h1{font-size:25pt;font-weight:900;color:white;}
QLabel#section{font-size:17pt;font-weight:800;}
QLabel#muted{color:#8fa4c2;}
QPushButton{background:transparent;color:#b8c7dc;border:0;border-radius:9px;padding:10px;text-align:left;}
QPushButton:hover{background:#1b304c;color:white;}
QPushButton#primary{background:#168ff0;color:white;font-weight:800;border-radius:20px;padding:11px 17px;}
QPushButton#round{background:#1b304c;border:1px solid #2e4b70;border-radius:20px;color:white;padding:9px 13px;}
QLineEdit,QListWidget{background:#101d30;border:1px solid #29415f;border-radius:10px;padding:9px;color:white;}
QListWidget{border:0;} QListWidget::item{padding:10px;border-radius:8px;}
QListWidget::item:selected,QListWidget::item:hover{background:#1a3454;}
QSlider::groove:horizontal{height:5px;background:#30445f;border-radius:2px;}
QSlider::handle:horizontal{background:#65bdff;width:12px;margin:-4px 0;border-radius:6px;}
QMenuBar{background:#0b1424;color:#a9bdd9;padding:5px;}
QMenuBar::item:selected,QMenu::item:selected{background:#1b3c63;color:white;}
QMenu{background:#101d30;color:#eaf3ff;border:1px solid #29415f;padding:6px;}
QToolTip{background:#132744;color:#f4f8ff;border:1px solid #42658e;padding:6px;}
QScrollBar:vertical{background:#0b1424;width:8px;margin:3px;border-radius:4px;}
QScrollBar::handle:vertical{background:#29486e;min-height:28px;border-radius:4px;}
QScrollBar::add-line:vertical,QScrollBar::sub-line:vertical{height:0;}
QPushButton#primary:hover{background:#36a5ff;}
QPushButton#round:hover{background:#29486e;border-color:#5a8ac0;}
QLineEdit:focus{border:1px solid #65bdff;}
QListWidget::item{margin:2px 3px;}
QFrame#player{background:qlineargradient(x1:0,y1:0,x2:1,y2:1,stop:0 #142743,stop:1 #111d30);border:1px solid #345477;}
"""
class CatalogSearch(QThread):
    finished_tracks = Signal(list)
    failed = Signal(str)
    def __init__(self, query):
        super().__init__(); self.query=query
    def get_json(self, url):
        req=Request(url, headers={"User-Agent":"PM-Music-Player/1.0"})
        with urlopen(req, timeout=18) as r: return json.loads(r.read().decode("utf-8"))
    def run(self):
        try:
            params={"q":f"mediatype:audio AND ({self.query})","fl[]":["identifier","title","creator"],"rows":15,"page":1,"output":"json"}
            docs=self.get_json("https://archive.org/advancedsearch.php?"+urlencode(params,doseq=True)).get("response",{}).get("docs",[])
            found=[]
            for d in docs[:12]:
                ident=d.get("identifier")
                if not ident: continue
                try:
                    meta=self.get_json("https://archive.org/metadata/"+quote(ident,safe=""))
                    license_url=str(meta.get("metadata",{}).get("licenseurl","")).lower()
                    if not ("creativecommons.org" in license_url or "publicdomain" in license_url or "public domain" in license_url): continue
                    audio=next((x for x in meta.get("files",[]) if str(x.get("name","")).lower().endswith(".mp3") and not x.get("private")),None)
                    if not audio: continue
                    filename=audio["name"]
                    found.append({"title":str(d.get("title") or ident),"creator":str(d.get("creator") or "Неизвестный исполнитель"),"url":"https://archive.org/download/"+quote(ident,safe="")+"/"+quote(filename,safe="/"),"identifier":ident,"license":license_url})
                except Exception: continue
            self.finished_tracks.emit(found)
        except Exception as e: self.failed.emit(str(e))

class PM(QMainWindow):
    def __init__(self):
        super().__init__(); self.setWindowTitle("PM"); self.resize(1180,760); self.setMinimumSize(900,600)
        self.tracks=[]; self.favs=set(); self.current=-1; self.mode="all"; self.online_results=[]; self.online_current=-1; self.catalog_worker=None
        self.player=QMediaPlayer(self); self.audio=QAudioOutput(self); self.player.setAudioOutput(self.audio); self.audio.setVolume(.7)
        self.player.positionChanged.connect(self.position); self.player.durationChanged.connect(self.duration)
        self.player.mediaStatusChanged.connect(self.status); self.player.playbackStateChanged.connect(self.state)
        self.ui(); self.load(); self.refresh()
    def ui(self):
        root=QWidget(objectName="root"); self.setCentralWidget(root); outer=QHBoxLayout(root); outer.setContentsMargins(0,0,0,0); outer.setSpacing(0)
        side=QFrame(objectName="side"); side.setFixedWidth(215); s=QVBoxLayout(side); s.setContentsMargins(18,24,16,18)
        s.addWidget(QLabel("♫ PM",objectName="brand")); s.addSpacing(25); s.addWidget(QLabel("МЕНЮ",objectName="muted"))
        for txt,mode in [("⌂  Главная","all"),("♡  Избранное","favorites"),("☁  Онлайн-каталог","online")]:
            b=QPushButton(txt); b.clicked.connect(lambda _,m=mode:self.set_mode(m)); s.addWidget(b)
        s.addSpacing(20); s.addWidget(QLabel("ТВОЯ КОЛЛЕКЦИЯ",objectName="muted")); s.addWidget(QLabel("Локальная музыка",objectName="muted")); s.addStretch()
        add=QPushButton("＋  Добавить музыку",objectName="primary"); add.clicked.connect(self.add); s.addWidget(add); outer.addWidget(side)
        center=QWidget(); c=QVBoxLayout(center); c.setContentsMargins(25,20,25,12)
        top=QHBoxLayout(); top.addWidget(QLabel("Твоя музыкальная волна",objectName="section"),1)
        self.search=QLineEdit(); self.search.setPlaceholderText("Поиск трека или исполнителя…"); self.search.setFixedWidth(310); self.search.textChanged.connect(self.refresh); top.addWidget(self.search); c.addLayout(top)
        hero=QFrame(objectName="hero"); hero.setMinimumHeight(175); h=QHBoxLayout(hero); h.setContentsMargins(25,20,25,20)
        v=QVBoxLayout(); v.addWidget(QLabel("ТВОЙ ЗВУК. ТВОИ ПРАВИЛА.",objectName="muted")); v.addWidget(QLabel("Включай своё.",objectName="h1"))
        v.addWidget(QLabel("Собери библиотеку, сохраняй любимое и слушай без лишнего шума.")); v.addStretch()
        hb=QPushButton("＋  Импортировать треки",objectName="primary"); hb.clicked.connect(self.add); v.addWidget(hb,0,Qt.AlignmentFlag.AlignLeft); h.addLayout(v,1)
        disc=QLabel("♫"); disc.setAlignment(Qt.AlignmentFlag.AlignCenter); disc.setFixedSize(130,130); disc.setStyleSheet("background:rgba(255,255,255,.13);border:1px solid #8bb9e8;border-radius:65px;font-size:58pt;color:white;"); h.addWidget(disc); c.addWidget(hero)
        c.addWidget(QLabel("Подборки и настроение",objectName="section"))
        cards=QHBoxLayout()
        for title,sub,color in [("На повторе","Любимое снова","#175e91"),("Новые открытия","Твоя коллекция","#55418e"),("Только своё","Личная музыка","#176d70")]:
            card=QFrame(); card.setMinimumHeight(105); card.setStyleSheet(f"QFrame{{background:{color};border-radius:13px;}}")
            l=QVBoxLayout(card); l.addStretch(); t=QLabel(title); t.setStyleSheet("font-size:13pt;font-weight:800;color:white;"); l.addWidget(t); l.addWidget(QLabel(sub)); cards.addWidget(card)
        c.addLayout(cards); row=QHBoxLayout(); row.addWidget(QLabel("Твоя библиотека",objectName="section"),1); self.count=QLabel("0 треков",objectName="muted"); row.addWidget(self.count); c.addLayout(row)
        self.list=QListWidget(); self.list.itemDoubleClicked.connect(self.play_selected); c.addWidget(self.list,1); outer.addWidget(center,1)
        player=QFrame(objectName="player"); p=QVBoxLayout(player); p.setContentsMargins(16,10,16,10)
        r=QHBoxLayout(); self.title=QLabel("Выбери композицию"); self.title.setStyleSheet("font-weight:800;font-size:11pt;"); r.addWidget(self.title,1); self.exp=QLabel(""); self.exp.setStyleSheet("color:#6bc4ff;font-weight:800;"); r.addWidget(self.exp); p.addLayout(r)
        controls=QHBoxLayout()
        self.fav=QPushButton("♡",objectName="round"); self.fav.clicked.connect(self.favorite)
        prev=QPushButton("⏮",objectName="round"); prev.clicked.connect(lambda:self.play((self.current-1)%len(self.tracks)) if self.tracks else None)
        self.playbtn=QPushButton("▶",objectName="primary"); self.playbtn.clicked.connect(self.toggle)
        nxt=QPushButton("⏭",objectName="round"); nxt.clicked.connect(lambda:self.play((self.current+1)%len(self.tracks)) if self.tracks else None)
        self.bar=QSlider(Qt.Orientation.Horizontal); self.bar.setRange(0,0); self.bar.sliderMoved.connect(self.player.setPosition)
        self.clock=QLabel("0:00 / 0:00",objectName="muted")
        for w in [self.fav,prev,self.playbtn,nxt]: controls.addWidget(w)
        controls.addWidget(self.bar,1); controls.addWidget(self.clock); p.addLayout(controls); c.addWidget(player)
        self.setStyleSheet(STYLE)
        # A soft entrance animation keeps the desktop shell from appearing abruptly.
        from PySide6.QtWidgets import QGraphicsOpacityEffect
        effect = QGraphicsOpacityEffect(root)
        root.setGraphicsEffect(effect)
        effect.setOpacity(0.0)
        self._intro = QPropertyAnimation(effect, b"opacity", self)
        self._intro.setDuration(420)
        self._intro.setStartValue(0.0)
        self._intro.setEndValue(1.0)
        self._intro.setEasingCurve(QEasingCurve.Type.OutCubic)
        self._intro.start()
        menu=self.menuBar().addMenu("Файл"); a=QAction("Добавить музыку",self); a.triggered.connect(self.add); menu.addAction(a)
    def load(self):
        try:
            d=json.loads(DB.read_text(encoding="utf-8")); self.tracks=[x for x in d["tracks"] if Path(x["path"]).exists()]; self.favs=set(d.get("favorites",[]))
        except Exception: self.tracks=[]; self.favs=set()
    def save(self):
        DATA.mkdir(parents=True,exist_ok=True); DB.write_text(json.dumps({"tracks":self.tracks,"favorites":list(self.favs)},ensure_ascii=False,indent=2),encoding="utf-8")
    def add(self):
        fs,_=QFileDialog.getOpenFileNames(self,"Добавить аудио",str(Path.home()),"Audio (*.mp3 *.flac *.wav *.ogg *.m4a *.aac)")
        for f in fs:
            path=str(Path(f).resolve())
            if not any(t["path"]==path for t in self.tracks): self.tracks.append({"path":path,"explicit":False})
        self.save(); self.refresh()
    def refresh(self):
        if not hasattr(self,"list"): return
        self.list.clear(); q=self.search.text().lower(); n=0
        if self.mode=="online":
            for i,t in enumerate(self.online_results):
                label=t["title"]+" — "+t["creator"]+"  •  CC / Public Domain"
                if q and q not in label.lower(): continue
                item=QListWidgetItem("☁   "+label); item.setData(Qt.ItemDataRole.UserRole,("online",i)); self.list.addItem(item); n+=1
            self.count.setText(str(n)+" онлайн-треков"); return
        for i,t in enumerate(self.tracks):
            name=Path(t["path"]).stem
            if self.mode=="favorites" and t["path"] not in self.favs: continue
            if q and q not in name.lower(): continue
            self.list.addItem(QListWidgetItem(("♫   "+name)+("   • EXPLICIT" if t.get("explicit") else "")+("   ♥" if t["path"] in self.favs else "")))
            self.list.item(self.list.count()-1).setData(Qt.ItemDataRole.UserRole,i); n+=1
        self.count.setText(f"{n} треков")
    def set_mode(self,m):
        self.mode=m
        self.search.setPlaceholderText("Поиск в Internet Archive — Enter для загрузки…" if m=="online" else "Поиск трека или исполнителя…")
        self.refresh()
        if m=="online" and not self.online_results: self.search_online()
    def search_online(self):
        if self.mode!="online": return
        q=self.search.text().strip() or "collection:opensource_audio"
        self.count.setText("Ищем музыку с открытой лицензией…")
        self.catalog_worker=CatalogSearch(q); self.catalog_worker.finished_tracks.connect(self.catalog_loaded); self.catalog_worker.failed.connect(lambda e:self.count.setText("Не удалось загрузить каталог: "+e)); self.catalog_worker.start()
    def catalog_loaded(self, tracks):
        self.online_results=tracks; self.refresh()
        if not tracks: self.count.setText("Ничего не найдено. Попробуй другой запрос.")
    def play_selected(self):
        it=self.list.currentItem()
        if not it: return
        data=it.data(Qt.ItemDataRole.UserRole)
        if isinstance(data,tuple) and data[0]=="online": self.play_online(data[1])
        else: self.play(data)
    def play_online(self,i):
        if not 0<=i<len(self.online_results): return
        t=self.online_results[i]; self.online_current=i; self.current=-1
        self.player.setSource(QUrl(t["url"])); self.player.play()
        self.title.setText(t["title"]+" — "+t["creator"]); self.exp.setText("CC / PUBLIC DOMAIN"); self.fav.setText("♡")
    def play(self,i):
        if not 0<=i<len(self.tracks): return
        self.current=i; t=self.tracks[i]; self.player.setSource(QUrl.fromLocalFile(t["path"])); self.player.play()
        self.title.setText(Path(t["path"]).stem); self.exp.setText("EXPLICIT" if t.get("explicit") else ""); self.fav.setText("♥" if t["path"] in self.favs else "♡")
    def toggle(self):
        if self.current<0 and self.online_current<0: self.play_selected()
        elif self.player.playbackState()==QMediaPlayer.PlaybackState.PlayingState: self.player.pause()
        else: self.player.play()
    def state(self,s): self.playbtn.setText("Ⅱ" if s==QMediaPlayer.PlaybackState.PlayingState else "▶")
    def status(self,s):
        if s==QMediaPlayer.MediaStatus.EndOfMedia and self.tracks: self.play((self.current+1)%len(self.tracks))
    def favorite(self):
        if self.current<0:return
        p=self.tracks[self.current]["path"]
        if p in self.favs:self.favs.remove(p)
        else:self.favs.add(p)
        self.save(); self.refresh(); self.fav.setText("♥" if p in self.favs else "♡")
    def position(self,x):
        self.bar.blockSignals(True); self.bar.setValue(x); self.bar.blockSignals(False); self.time(x,self.player.duration())
    def duration(self,x): self.bar.setRange(0,x); self.time(self.player.position(),x)
    def time(self,a,b):
        f=lambda x:f"{x//60000}:{(x//1000)%60:02d}"
        self.clock.setText(f"{f(a)} / {f(b)}")
    def closeEvent(self,e):
        self.save(); self.player.stop()
        if self.catalog_worker and self.catalog_worker.isRunning(): self.catalog_worker.wait(1500)
        e.accept()
if __name__=="__main__":
    app=QApplication(sys.argv); app.setFont(QFont("Segoe UI",10)); w=PM(); w.show(); sys.exit(app.exec())
