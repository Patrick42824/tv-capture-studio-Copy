import argparse
import socket
import struct
import time
from pathlib import Path

import cv2
import numpy as np

PORT_DEFAULT = 8765


def read_exact(conn, size):
    chunks = bytearray()
    while len(chunks) < size:
        part = conn.recv(size - len(chunks))
        if not part:
            return None
        chunks.extend(part)
    return bytes(chunks)


def main():
    parser = argparse.ArgumentParser(description="TV Capture Studio Windows receiver")
    parser.add_argument("--port", type=int, default=PORT_DEFAULT)
    parser.add_argument("--output", default=str(Path.home() / "Videos" / "TV Capture Studio"))
    args = parser.parse_args()
    out_dir = Path(args.output)
    out_dir.mkdir(parents=True, exist_ok=True)

    server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    server.bind(("0.0.0.0", args.port))
    server.listen(1)
    print(f"Listening on TCP port {args.port}")
    print("Find this laptop's IPv4 address with: ipconfig")
    print("Start the TV app and enter that IPv4 address. Press R to record, Q to quit.")
    conn, address = server.accept()
    print(f"TV connected: {address[0]}")
    writer = None
    recording = False
    last_frame = None
    fps = 12.0

    try:
        while True:
            header = read_exact(conn, 4)
            if header is None:
                print("TV disconnected")
                break
            frame_size = struct.unpack(">I", header)[0]
            if frame_size <= 0 or frame_size > 12_000_000:
                print("Invalid frame size; closing connection")
                break
            payload = read_exact(conn, frame_size)
            if payload is None:
                break
            frame = cv2.imdecode(np.frombuffer(payload, dtype=np.uint8), cv2.IMREAD_COLOR)
            if frame is None:
                continue
            last_frame = frame
            view = frame.copy()
            status = "RECORDING" if recording else "LIVE PREVIEW"
            cv2.putText(view, f"TV Capture Studio | {status} | R: record  Q: quit",
                        (12, 28), cv2.FONT_HERSHEY_SIMPLEX, 0.55, (255, 255, 255), 2, cv2.LINE_AA)
            cv2.imshow("TV Capture Studio - TCL Google TV", view)
            key = cv2.waitKey(1) & 0xFF
            if key == ord('q'):
                break
            if key == ord('r'):
                recording = not recording
                if recording and last_frame is not None:
                    stamp = time.strftime("%Y%m%d-%H%M%S")
                    path = out_dir / f"TCL-TV-{stamp}.mp4"
                    h, w = last_frame.shape[:2]
                    writer = cv2.VideoWriter(str(path), cv2.VideoWriter_fourcc(*"mp4v"), fps, (w, h))
                    if not writer.isOpened():
                        writer = None
                        recording = False
                        print("Could not create MP4. Check Windows video codec support.")
                    else:
                        print(f"Recording to: {path}")
                elif not recording and writer is not None:
                    writer.release()
                    writer = None
                    print("Recording saved.")
            if recording and writer is not None:
                writer.write(frame)
    except KeyboardInterrupt:
        pass
    finally:
        if writer is not None:
            writer.release()
        conn.close()
        server.close()
        cv2.destroyAllWindows()


if __name__ == "__main__":
    main()
