# /// script
# requires-python = ">=3.10"
# dependencies = ["windows-capture"]
# ///
"""Record ONE window with Windows Graphics Capture (works while the window is covered, behind other
windows or off-screen, unlike gdigrab/ddagrab which copy screen pixels) into an mkv via ffmpeg.

    uv run wgc_capture.py --hwnd 123456 --out raw.mkv [--fps 30] [--crop W H]
Stops when a line is received on stdin (or stdin closes). Prints "READY WxH" once frames flow.
"""
import argparse
import subprocess
import sys
import threading
import time

from windows_capture import WindowsCapture


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--hwnd", type=int, required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--fps", type=int, default=30)
    ap.add_argument("--crop", nargs=2, type=int, metavar=("W", "H"), help="crop top-left W x H (client area)")
    ap.add_argument("--snapshot", help="write one PNG of the first frame and exit")
    a = ap.parse_args()

    state = {"frame": None}
    lock = threading.Lock()
    cap = WindowsCapture(cursor_capture=False, draw_border=False, window_hwnd=a.hwnd)

    @cap.event
    def on_frame_arrived(frame, control):
        buf = frame.frame_buffer  # H x W x 4, BGRA
        with lock:
            state["frame"] = buf.copy()

    @cap.event
    def on_closed():
        pass

    ctl = cap.start_free_threaded()
    t_end = time.time() + 15
    while state["frame"] is None and time.time() < t_end:
        time.sleep(0.05)
    if state["frame"] is None:
        print("NOFRAME", flush=True)
        ctl.stop()
        return 1
    h, w = state["frame"].shape[:2]
    if a.crop:
        w, h = min(w, a.crop[0]), min(h, a.crop[1])

    def current():
        with lock:
            f = state["frame"]
        return f[:h, :w, :]

    if a.snapshot:
        import cv2
        cv2.imwrite(a.snapshot, current()[:, :, :3])
        ctl.stop()
        return 0

    ff = subprocess.Popen(
        ["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", f"{w}x{h}",
         "-framerate", str(a.fps), "-i", "-", "-c:v", "libx264", "-preset", "ultrafast", "-crf", "14",
         "-pix_fmt", "yuv420p", a.out], stdin=subprocess.PIPE)
    stop = threading.Event()

    def waiter():
        sys.stdin.readline()
        stop.set()

    threading.Thread(target=waiter, daemon=True).start()
    print(f"READY {w}x{h}", flush=True)
    period, n, t0 = 1.0 / a.fps, 0, time.time()
    while not stop.is_set():
        ff.stdin.write(current().tobytes())
        n += 1
        delay = t0 + n * period - time.time()
        if delay > 0:
            time.sleep(delay)
    ff.stdin.close()
    ff.wait()
    ctl.stop()
    return 0


if __name__ == "__main__":
    sys.exit(main())
