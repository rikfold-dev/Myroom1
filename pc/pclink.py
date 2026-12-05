import http.server, socketserver, socket, threading, secrets, json, subprocess, tkinter as tk
from tkinter import messagebox
from pathlib import Path
import sys

HTTP_PORT = 8765
DISCOVERY_PORT = 37020
PIN_FILE = Path.home() / ".pclink_pin"

def get_pin():
    if PIN_FILE.exists():
        return PIN_FILE.read_text().strip()
    pin = f"{secrets.randbelow(1000000):06d}"
    PIN_FILE.write_text(pin)
    return pin

PIN = get_pin()

class Handler(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/shutdown":
            self.send_error(404); return
        try:
            n = int(self.headers.get("Content-Length", "0"))
            data = json.loads(self.rfile.read(n).decode("utf-8"))
        except Exception:
            self.send_error(400); return
        if data.get("pin") != PIN:
            self.send_error(403, "Неверный код"); return
        self.send_response(200); self.end_headers()
        self.wfile.write("OK".encode())
        threading.Thread(target=lambda: subprocess.run(["shutdown", "/s", "/t", "5"]), daemon=True).start()

    def log_message(self, *_):
        pass

class ReusableTCPServer(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True

def http_server():
    with ReusableTCPServer(("0.0.0.0", HTTP_PORT), Handler) as server:
        server.serve_forever()

def discovery_server():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind(("", DISCOVERY_PORT))
    while True:
        try:
            data, addr = s.recvfrom(1024)
            if data.strip() == b"PCLINK_DISCOVER":
                s.sendto(f"PCLINK|{socket.gethostname()}|{HTTP_PORT}".encode(), addr)
        except OSError:
            pass

def enable_startup():
    if sys.platform != "win32":
        return False
    import shutil
    exe = sys.executable
    if getattr(sys, "frozen", False):
        target = Path(exe)
    else:
        return False
    startup = Path.home() / "AppData/Roaming/Microsoft/Windows/Start Menu/Programs/Startup"
    startup.mkdir(parents=True, exist_ok=True)
    link = startup / "PC Link.exe"
    try:
        import winshell
        winshell.CreateShortcut(Path=str(link), Target= str(target), WorkingDirectory=str(target.parent))
        return True
    except Exception:
        # Simple .bat fallback
        bat = startup / "PC Link.bat"
        bat.write_text(f'@echo off\nstart "" "{target}"\n', encoding="utf-8")
        return True

def main():
    threading.Thread(target=http_server, daemon=True).start()
    threading.Thread(target=discovery_server, daemon=True).start()
    root = tk.Tk()
    root.title("PC Link")
    root.geometry("360x230")
    root.configure(bg="#111318")
    root.resizable(False, False)
    tk.Label(root, text="PC LINK", fg="white", bg="#111318", font=("Segoe UI", 19, "bold")).pack(pady=(20, 6))
    tk.Label(root, text="Компьютер доступен в вашей Wi-Fi сети", fg="#aeb4c0", bg="#111318", font=("Segoe UI", 10)).pack()
    tk.Label(root, text=f"КОД ПРИВЯЗКИ: {PIN}", fg="#75d69c", bg="#111318", font=("Segoe UI", 18, "bold")).pack(pady=18)
    tk.Label(root, text="Откройте приложение на телефоне и введите код", fg="#aeb4c0", bg="#111318", font=("Segoe UI", 9)).pack()
    tk.Label(root, text="Для работы оба устройства должны быть в одной Wi-Fi сети.", fg="#737b89", bg="#111318", font=("Segoe UI", 8)).pack(pady=12)
    root.mainloop()

if __name__ == "__main__":
    main()
