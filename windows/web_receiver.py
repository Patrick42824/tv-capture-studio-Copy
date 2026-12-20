"""Lightweight browser-based receiver for TV Capture Studio.

Uses only Python's standard library. The Android TV companion app sends
length-prefixed JPEG frames to TCP 8765. This server exposes an MJPEG preview
and a browser UI on HTTP 8780. Recording is performed by the browser as WebM.
"""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from socketserver import ThreadingTCPServer, BaseRequestHandler
from threading import Condition, Thread
from pathlib import Path
import json
import socket
import struct
import time

BASE = Path(__file__).resolve().parents[1]
WEB_DIR = BASE / "web"
TCP_HOST, TCP_PORT = "0.0.0.0", 8765
HTTP_HOST, HTTP_PORT = "0.0.0.0", 8780
state = {"frame": None, "last_frame": 0.0, "tv_connected": False, "frames": 0}
condition = Condition()


def recv_exact(sock, n):
    data = bytearray()
    while len(data) < n:
        chunk = sock.recv(n - len(data))
        if not chunk:
            return None
        data.extend(chunk)
    return bytes(data)


class TVHandler(BaseRequestHandler):
    def handle(self):
        with condition:
            state["tv_connected"] = True
        print(f"TV connected from {self.client_address[0]}")
        try:
            self.request.settimeout(30)
            while True:
                header = recv_exact(self.request, 4)
                if header is None:
                    break
                size = struct.unpack(">I", header)[0]
                if size < 1 or size > 12_000_000:
                    break
                frame = recv_exact(self.request, size)
                if frame is None:
                    break
                with condition:
                    state["frame"] = frame
                    state["last_frame"] = time.time()
                    state["frames"] += 1
                    condition.notify_all()
        except (OSError, ConnectionError):
            pass
        finally:
            with condition:
                state["tv_connected"] = False
                condition.notify_all()
            print("TV disconnected")


class ThreadedTCPServer(ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


class WebHandler(BaseHTTPRequestHandler):
    def log_message(self, *_args):
        pass

    def do_GET(self):
        if self.path in ("/", "/index.html"):
            body = (WEB_DIR / "index.html").read_bytes()
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif self.path == "/status":
            with condition:
                payload = {"connected": state["tv_connected"],
                           "receiving": state["frame"] is not None and time.time()-state["last_frame"] < 3,
                           "frames": state["frames"]}
            body = json.dumps(payload).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif self.path == "/stream.mjpg":
            self.send_response(200)
            self.send_header("Cache-Control", "no-store, no-cache, must-revalidate")
            self.send_header("Pragma", "no-cache")
            self.send_header("Content-Type", "multipart/x-mixed-replace; boundary=frame")
            self.end_headers()
            last_sent = None
            try:
                while True:
                    with condition:
                        condition.wait_for(lambda: state["frame"] is not None and state["frame"] is not last_sent, timeout=2)
                        frame = state["frame"]
                    if frame is None:
                        continue
                    self.wfile.write(b"--frame\r\nContent-Type: image/jpeg\r\nContent-Length: " + str(len(frame)).encode() + b"\r\n\r\n" + frame + b"\r\n")
                    self.wfile.flush()
                    last_sent = frame
            except (BrokenPipeError, ConnectionResetError, OSError):
                return
        else:
            self.send_error(404)


def main():
    tcp = ThreadedTCPServer((TCP_HOST, TCP_PORT), TVHandler)
    Thread(target=tcp.serve_forever, daemon=True).start()
    http = ThreadingHTTPServer((HTTP_HOST, HTTP_PORT), WebHandler)
    print("\nTV Capture Studio Web is ready")
    print("On this laptop: http://localhost:8780")
    print("On another device: http://<LAPTOP-WIFI-IP>:8780")
    print("TV companion app sends frames to <LAPTOP-WIFI-IP>:8765")
    print("Keep TV and laptop on the same Wi-Fi. Allow Python on Private networks only.\n")
    try:
        http.serve_forever()
    except KeyboardInterrupt:
        print("Stopping...")
    finally:
        http.shutdown()
        tcp.shutdown()
        tcp.server_close()


if __name__ == "__main__":
    main()
