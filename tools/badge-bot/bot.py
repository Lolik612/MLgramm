#!/usr/bin/env python3
"""MLgramm badge admin bot. Standard library only.

Only the admin (ADMIN_ID, the numeric Telegram id of @Offr_Note) can use it.
It keeps badges.json and serves it over HTTP, the app downloads it from BADGES_URL.

Commands (send them to the bot in a private chat):
  /give user <id> [text]    badge for a user
  /give chat <id> [text]    badge for a channel or group (id as the app shows it, without -100)
  /remove user|chat <id>
  /list
  /emoji <custom_emoji_id>  default badge icon for new badges

Text may contain {name}, it is replaced with the user's or channel's name.

Environment: BOT_TOKEN, ADMIN_ID, PORT (default 8080), DATA_FILE (default badges.json)
"""
import json
import os
import threading
import time
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, HTTPServer

TOKEN = os.environ["BOT_TOKEN"]
ADMIN_ID = int(os.environ["ADMIN_ID"])
PORT = int(os.environ.get("PORT", "8080"))
DATA_FILE = os.environ.get("DATA_FILE", "badges.json")
DEFAULT_EMOJI = 5391059537102927631  # replace with the id of your MLG custom emoji via /emoji

lock = threading.Lock()


def load():
    try:
        with open(DATA_FILE, encoding="utf-8") as f:
            data = json.load(f)
    except FileNotFoundError:
        data = {}
    data.setdefault("users", {})
    data.setdefault("chats", {})
    data.setdefault("_emoji", DEFAULT_EMOJI)
    return data


def save(data):
    tmp = DATA_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
    os.replace(tmp, DATA_FILE)


def public_view(data):
    return {"users": data["users"], "chats": data["chats"]}


def handle(text):
    parts = text.strip().split(maxsplit=3)
    if not parts:
        return "?"
    cmd = parts[0].split("@")[0].lower()
    with lock:
        data = load()
        if cmd in ("/start", "/help"):
            return __doc__
        if cmd == "/list":
            lines = [f"user {k}: {v.get('text', '')}" for k, v in data["users"].items()]
            lines += [f"chat {k}: {v.get('text', '')}" for k, v in data["chats"].items()]
            return "\n".join(lines) or "Empty"
        if cmd == "/emoji" and len(parts) == 2 and parts[1].isdigit():
            data["_emoji"] = int(parts[1])
            save(data)
            return "Default emoji set"
        if cmd in ("/give", "/remove") and len(parts) >= 3 and parts[1] in ("user", "chat") and parts[2].lstrip("-").isdigit():
            section = "users" if parts[1] == "user" else "chats"
            key = str(abs(int(parts[2])))
            if cmd == "/remove":
                removed = data[section].pop(key, None)
                save(data)
                return "Removed" if removed else "Not found"
            entry = {"emoji": data["_emoji"]}
            if len(parts) == 4 and parts[3].strip():
                entry["text"] = parts[3].strip()
            data[section][key] = entry
            save(data)
            return f"Badge given to {parts[1]} {key}"
    return "Unknown command, see /help"


def api(method, **params):
    url = f"https://api.telegram.org/bot{TOKEN}/{method}"
    req = urllib.request.Request(url, data=urllib.parse.urlencode(params).encode())
    with urllib.request.urlopen(req, timeout=70) as r:
        return json.load(r)


def poll():
    offset = 0
    while True:
        try:
            res = api("getUpdates", offset=offset, timeout=50)
            for upd in res.get("result", []):
                offset = upd["update_id"] + 1
                msg = upd.get("message") or {}
                if not msg.get("text"):
                    continue
                # silently ignore everyone except the admin
                if msg.get("from", {}).get("id") != ADMIN_ID or msg["chat"]["type"] != "private":
                    continue
                api("sendMessage", chat_id=msg["chat"]["id"], text=handle(msg["text"]))
        except Exception as e:
            print("poll error:", e, flush=True)
            time.sleep(5)


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path.split("?")[0] != "/badges.json":
            self.send_error(404)
            return
        with lock:
            body = json.dumps(public_view(load()), ensure_ascii=False).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Cache-Control", "no-cache")
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


if __name__ == "__main__":
    threading.Thread(target=poll, daemon=True).start()
    print(f"serving /badges.json on :{PORT}", flush=True)
    HTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
