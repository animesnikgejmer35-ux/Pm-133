# PM Account Server (POCO C65 / Termux)

This is the account backend for PM Android and PM Windows.

## Features
- Username + email registration; username/email login
- PBKDF2-HMAC-SHA256 password hashes (310,000 rounds, random salt)
- Random bearer sessions; only token hashes are stored
- SQLite database in `~/.pm_server/accounts.sqlite3`
- Rate limit: 12 authentication attempts per client IP per 5 minutes
- No public API documentation

## Termux install
```sh
pkg update
pkg install python
python -m pip install -r requirements.txt
```
Copy `main.py` and `requirements.txt` into `~/pm-account-server/`, then:
```sh
cd ~/pm-account-server
uvicorn main:app --host 0.0.0.0 --port 8765
```

Check health:
```sh
curl http://127.0.0.1:8765/health
```

## Important security limits
This initial server is for a trusted private Wi-Fi network only. HTTP does not encrypt passwords or bearer tokens in transit. Do not port-forward it, expose it to the public internet, or use it on public Wi-Fi. For internet access, deploy behind HTTPS (for example, a reverse proxy with a valid TLS certificate) and add email verification, password reset, backups, and monitoring. Email is collected but is not verified by this MVP.
