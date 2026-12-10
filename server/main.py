from __future__ import annotations

import hashlib
import hmac
import os
import secrets
import sqlite3
import time
from pathlib import Path
from typing import Optional

from fastapi import Depends, FastAPI, Header, HTTPException, Request
from pydantic import BaseModel, EmailStr, Field

DATA_DIR = Path.home() / ".pm_server"
DATA_DIR.mkdir(mode=0o700, parents=True, exist_ok=True)
DB_PATH = DATA_DIR / "accounts.sqlite3"
TOKEN_PEPPER_PATH = DATA_DIR / ".token_pepper"
if not TOKEN_PEPPER_PATH.exists():
    TOKEN_PEPPER_PATH.write_text(secrets.token_hex(32))
    TOKEN_PEPPER_PATH.chmod(0o600)
TOKEN_PEPPER = TOKEN_PEPPER_PATH.read_text().strip().encode()
PBKDF2_ROUNDS = 310_000
SESSION_SECONDS = 60 * 60 * 24 * 30

app = FastAPI(title="PM Account Server", docs_url=None, redoc_url=None, openapi_url=None)
attempts: dict[str, list[float]] = {}

class RegisterInput(BaseModel):
    username: str = Field(min_length=3, max_length=24, pattern=r"^[a-zA-Z0-9_.-]+$")
    email: EmailStr
    password: str = Field(min_length=10, max_length=128)

class LoginInput(BaseModel):
    login: str = Field(min_length=3, max_length=254)
    password: str = Field(min_length=1, max_length=128)

def db():
    conn = sqlite3.connect(DB_PATH, timeout=15)
    conn.row_factory = sqlite3.Row
    return conn

def init_db():
    with db() as c:
        c.execute("""CREATE TABLE IF NOT EXISTS users (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            username TEXT NOT NULL COLLATE NOCASE UNIQUE,
            email TEXT NOT NULL COLLATE NOCASE UNIQUE,
            password_hash TEXT NOT NULL,
            salt TEXT NOT NULL,
            created_at INTEGER NOT NULL
        )""")
        c.execute("""CREATE TABLE IF NOT EXISTS sessions (
            token_hash TEXT PRIMARY KEY,
            user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            expires_at INTEGER NOT NULL,
            created_at INTEGER NOT NULL
        )""")
        c.execute("CREATE TABLE IF NOT EXISTS favorites (user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE, track_id TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(user_id,track_id))")
        c.execute("PRAGMA journal_mode=WAL")

def password_hash(password: str, salt: bytes) -> str:
    return hashlib.pbkdf2_hmac("sha256", password.encode(), salt, PBKDF2_ROUNDS).hex()

def token_hash(token: str) -> str:
    return hmac.new(TOKEN_PEPPER, token.encode(), hashlib.sha256).hexdigest()

def rate_limit(request: Request):
    ip = request.client.host if request.client else "unknown"
    now = time.time()
    recent = [t for t in attempts.get(ip, []) if now - t < 300]
    if len(recent) >= 12:
        raise HTTPException(429, "Too many attempts. Try again in 5 minutes.")
    recent.append(now)
    attempts[ip] = recent

def issue_session(user_id: int) -> str:
    raw = secrets.token_urlsafe(40)
    now = int(time.time())
    with db() as c:
        c.execute("INSERT INTO sessions(token_hash,user_id,expires_at,created_at) VALUES(?,?,?,?)",
                  (token_hash(raw), user_id, now + SESSION_SECONDS, now))
    return raw

def current_user(authorization: Optional[str] = Header(default=None)):
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(401, "Authentication required")
    raw = authorization[7:].strip()
    if len(raw) < 40:
        raise HTTPException(401, "Invalid session")
    now = int(time.time())
    with db() as c:
        row = c.execute("""SELECT users.id, users.username, users.email
            FROM sessions JOIN users ON users.id=sessions.user_id
            WHERE sessions.token_hash=? AND sessions.expires_at>?""",
            (token_hash(raw), now)).fetchone()
    if not row:
        raise HTTPException(401, "Session expired or invalid")
    return dict(row)

@app.on_event("startup")
def startup():
    init_db()

@app.get("/")
def health():
    return {"service": "PM Account Server", "status": "online"}

@app.post("/auth/register")
def register(data: RegisterInput, request: Request):
    rate_limit(request)
    username = data.username.strip()
    email = str(data.email).strip().lower()
    salt = secrets.token_bytes(16)
    hashed = password_hash(data.password, salt)
    try:
        with db() as c:
            cur = c.execute("INSERT INTO users(username,email,password_hash,salt,created_at) VALUES(?,?,?,?,?)",
                            (username, email, hashed, salt.hex(), int(time.time())))
            user_id = cur.lastrowid
    except sqlite3.IntegrityError:
        raise HTTPException(409, "Username or email is already registered")
    return {"access_token": issue_session(user_id), "token_type": "bearer",
            "user": {"id": user_id, "username": username, "email": email}}

@app.post("/auth/login")
def login(data: LoginInput, request: Request):
    rate_limit(request)
    identity = data.login.strip()
    with db() as c:
        row = c.execute("SELECT * FROM users WHERE username=? COLLATE NOCASE OR email=? COLLATE NOCASE",
                        (identity, identity)).fetchone()
    if not row:
        raise HTTPException(401, "Incorrect login or password")
    expected = password_hash(data.password, bytes.fromhex(row["salt"]))
    if not hmac.compare_digest(expected, row["password_hash"]):
        raise HTTPException(401, "Incorrect login or password")
    return {"access_token": issue_session(row["id"]), "token_type": "bearer",
            "user": {"id": row["id"], "username": row["username"], "email": row["email"]}}

@app.get("/auth/me")
def me(user=Depends(current_user)):
    return {"user": user}

@app.post("/auth/logout")
def logout(authorization: Optional[str] = Header(default=None), user=Depends(current_user)):
    raw = authorization[7:].strip()
    with db() as c:
        c.execute("DELETE FROM sessions WHERE token_hash=?", (token_hash(raw),))
    return {"ok": True}

@app.get("/health")
def health_check():
    return {"status": "ok", "service": "PM Account Server"}


@app.get('/favorites')
def get_favorites(user=Depends(current_user)):
    with db() as c:
        rows = c.execute('SELECT track_id,title,artist,created_at FROM favorites WHERE user_id=? ORDER BY created_at DESC', (user['id'],)).fetchall()
    return {'favorites': [dict(row) for row in rows]}

class FavoriteInput(BaseModel):
    title: str = Field(min_length=1, max_length=500)
    artist: str = Field(min_length=1, max_length=300)

@app.put('/favorites/{track_id}')
def put_favorite(track_id: str, data: FavoriteInput, user=Depends(current_user)):
    if not track_id or len(track_id) > 500:
        raise HTTPException(400, 'Invalid track id')
    with db() as c:
        c.execute('INSERT INTO favorites(user_id,track_id,title,artist,created_at) VALUES(?,?,?,?,?) ON CONFLICT(user_id,track_id) DO UPDATE SET title=excluded.title, artist=excluded.artist', (user['id'], track_id, data.title, data.artist, int(time.time())))
    return {'ok': True}

@app.delete('/favorites/{track_id}')
def delete_favorite(track_id: str, user=Depends(current_user)):
    with db() as c:
        c.execute('DELETE FROM favorites WHERE user_id=? AND track_id=?', (user['id'], track_id))
    return {'ok': True}
