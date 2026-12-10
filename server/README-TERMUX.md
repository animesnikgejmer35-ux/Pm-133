# PM Account Server on POCO C65 (Termux)

This service is separate from the existing music server and listens on port 8766. It stores account data and favorites in `~/.pm_server/accounts.sqlite3`.

## Install

```sh
pkg update -y
pkg install -y python curl
mkdir -p ~/pm-account-server
cd ~/pm-account-server
curl -L https://raw.githubusercontent.com/animesnikgejmer35-ux/Pm-133/main/server/main.py -o main.py
curl -L https://raw.githubusercontent.com/animesnikgejmer35-ux/Pm-133/main/server/requirements.txt -o requirements.txt
python -m pip install --upgrade pip
python -m pip install -r requirements.txt
```

## Start

```sh
cd ~/pm-account-server
uvicorn main:app --host 127.0.0.1 --port 8766
```

In another Termux session, check it:

```sh
curl http://127.0.0.1:8766/health
```

Keep the current music server on port 8765 unchanged. This account service is loopback-only and is not exposed to the internet. Do not bind it to `0.0.0.0` or forward the port until secure HTTPS/tunnel access is configured. Android and Windows clients still need integration before favorites synchronize through this service.

## Backup

```sh
mkdir -p ~/pm-backups
cp -a ~/.pm_server ~/pm-backups/pm_server_$(date +%Y%m%d_%H%M%S)
```

Database path: `~/.pm_server/accounts.sqlite3`.
