#!/usr/bin/env python3
"""BetterModelsSpells GIF recorder.

    uv run tools/recorder/record.py all
    uv run tools/recorder/record.py fireball meteor --keep-open
    uv run tools/recorder/record.py fireball --no-launch      # reuse running server + client

See tools/recorder/README.md. Windows only. record.py itself is stdlib only; the window capture (Windows Graphics Capture) runs in
wgc_capture.py through `uv run`, which fetches the `windows-capture` package on first use.
"""
import argparse
import json
import math
import os
import re
import shutil
import socket
import subprocess
import sys
import threading
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import rcon as rconmod  # noqa: E402
import winutil  # noqa: E402

REPO = HERE.parent.parent
RUN = REPO / "run"
CLIENT_DIR = HERE / ".client"
RCON_PORT = 25575
RCON_PASSWORD = "recorder"
PLAYER = "Cam"
RES_W, RES_H = 854, 480
MC_VERSION = "26.3"
EYE = 1.62  # player eye height, spectator included

# Stage: a closed-wall arena high in the sky, far from anything else in the world.
SX, SZ, FLOOR_Y = 1000, 1000, 250
HALF = 16
ORIGIN = (SX + 0.5, FLOOR_Y + 1.0, SZ + 0.5)  # middle of the stage, standing height

PRESETS = {
    # az: 0 = behind the focus (looking along caster->target), 90 = left side, 180 = in front.
    # el: elevation angle in degrees. dist: None = auto (frames caster + target).
    "front": dict(focus="caster", az=150, el=8, dist=5.0),
    "back": dict(focus="mid", az=15, el=14, dist=None, dist_pad=6.5),
    "side": dict(focus="mid", az=90, el=6, dist=None, dist_pad=4.0),
    "top": dict(focus="mid", az=180, el=58, dist=None, dist_pad=4.0),
    "high": dict(focus="target", az=160, el=40, dist=8.0),
    "close": dict(focus="caster", az=155, el=4, dist=3.1, focus_y=1.2),
    "impact": dict(focus="target", az=120, el=18, dist=6.0, focus_y=1.0),
}


# --------------------------------------------------------------------------- helpers

def log(*a):
    print("[rec]", *a, flush=True)


def strip_fmt(s):
    return re.sub(r"§.", "", s)


def port_open(port, host="127.0.0.1"):
    try:
        with socket.create_connection((host, port), timeout=1):
            return True
    except OSError:
        return False


def connect_rcon(timeout=0):
    end = time.time() + timeout
    while True:
        try:
            return rconmod.Rcon(port=RCON_PORT, password=RCON_PASSWORD).connect()
        except (OSError, rconmod.RconError):
            if time.time() >= end:
                raise
            time.sleep(2)


class Server:
    def __init__(self):
        self.proc = None
        self.rc = None
        self.lock = threading.Lock()

    def ensure_properties(self):
        props = RUN / "server.properties"
        want = {
            "online-mode": "false", "enable-rcon": "true", "rcon.password": RCON_PASSWORD,
            "rcon.port": str(RCON_PORT), "spawn-protection": "0", "difficulty": "peaceful",
            "enforce-secure-profile": "false", "view-distance": "8", "simulation-distance": "8",
            "max-tick-time": "-1",
        }
        RUN.mkdir(exist_ok=True)
        lines = props.read_text(encoding="utf-8").splitlines() if props.exists() else []
        seen = set()
        out = []
        for ln in lines:
            k = ln.split("=", 1)[0]
            if k in want:
                out.append(f"{k}={want[k]}")
                seen.add(k)
            else:
                out.append(ln)
        out += [f"{k}={v}" for k, v in want.items() if k not in seen]
        props.write_text("\n".join(out) + "\n", encoding="utf-8")

    def start(self):
        if port_open(RCON_PORT):
            log("server already up (RCON reachable)")
        else:
            self.ensure_properties()
            log("starting gradlew runServer ...")
            gradlew = str(REPO / ("gradlew.bat" if os.name == "nt" else "gradlew"))
            logf = open(RUN / "recorder-gradle.log", "w")
            self.proc = subprocess.Popen([gradlew, "runServer"], cwd=REPO, stdin=subprocess.PIPE,
                                         stdout=logf, stderr=subprocess.STDOUT)
        self.rc = connect_rcon(timeout=600)
        log("RCON connected")

    def cmd(self, c):
        with self.lock:
            try:
                return strip_fmt(self.rc.command(c))
            except (OSError, rconmod.RconError):
                self.rc = connect_rcon(timeout=20)
                return strip_fmt(self.rc.command(c))

    def stop(self):
        try:
            if self.rc:
                self.cmd("stop")
        except Exception:
            pass
        if self.proc:
            try:
                self.proc.wait(timeout=90)
            except subprocess.TimeoutExpired:
                subprocess.run(["taskkill", "/T", "/F", "/PID", str(self.proc.pid)], capture_output=True)


# --------------------------------------------------------------------------- client

OPTIONS = {
    "tutorialStep": "none", "pauseOnLostFocus": "false", "narrator": "0", "onboardAccessibility": "false",
    "soundCategory_master": "0.0", "renderClouds": '"false"', "bobView": "false", "fov": "0.0",
    "guiScale": "2", "chatVisibility": "2", "skipMultiplayerWarning": "true", "joinedFirstServer": "true",
    "renderDistance": "8", "simulationDistance": "8", "maxFps": "60", "enableVsync": "false",
    "entityShadows": "false", "vignette": "false", "showSubtitles": "false", "musicToast": '"never"',
    "hideSplashTexts": "true", "screenEffectScale": "0.0", "fovEffectScale": "0.0", "particles": "0",
    "telemetryOptInExtra": "false", "realmsNotifications": "false", "gamma": "1.0", "ao": "true",
    "graphicsPreset": '"fancy"', "inactivityFpsLimit": '"minimized"', "allowServerListing": "false",
    "inGameNotification": "false", "autoSuggestions": "false", "mainHand": '"right"',
}


def seed_options():
    CLIENT_DIR.mkdir(exist_ok=True)
    path = CLIENT_DIR / "options.txt"
    vals = dict(OPTIONS)
    lines = path.read_text(encoding="utf-8").splitlines() if path.exists() else ["version:4903"]
    out, seen = [], set()
    for ln in lines:
        k = ln.split(":", 1)[0]
        if k in vals:
            out.append(f"{k}:{vals[k]}")
            seen.add(k)
        else:
            out.append(ln)
    out += [f"{k}:{v}" for k, v in vals.items() if k not in seen]
    path.write_text("\n".join(out) + "\n", encoding="utf-8")


class Client:
    def __init__(self):
        self.proc = None
        self.hwnd = None
        self.title = None
        self.hud_hidden = False
        self.parked = False

    def start(self, server):
        if winutil.find_window("Minecraft")[0] and PLAYER in server.cmd("list"):
            log("client already in game")
        else:
            seed_options()
            log("launching offline client via portablemc (first run downloads ~600 MB) ...")
            logf = open(CLIENT_DIR / "client.log", "w")
            uvx = shutil.which("uvx") or "uvx"
            self.proc = subprocess.Popen(
                [uvx, "portablemc", "start", MC_VERSION, "-u", PLAYER, "--join-server", "localhost",
                 "--resolution", f"{RES_W}x{RES_H}", "--main-dir", str(CLIENT_DIR)],
                stdout=logf, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL)
            end = time.time() + 900
            while time.time() < end:
                hw, _t = winutil.find_window("Minecraft")
                if hw and not self.parked:
                    winutil.park(hw, RES_W, RES_H)  # get the window off the user's screen ASAP
                    self.parked = True
                if PLAYER in server.cmd("list"):
                    break
                if self.proc.poll() is not None:
                    raise RuntimeError(f"client exited early, see {CLIENT_DIR / 'client.log'}")
                time.sleep(3)
            else:
                raise RuntimeError("client never joined the server")
        self.hwnd, self.title = winutil.find_window("Minecraft")
        if not self.hwnd:
            raise RuntimeError("Minecraft window not found")
        log("client in game, window title:", self.title)
        winutil.park(self.hwnd, RES_W, RES_H)
        server.cmd(f"gamemode spectator {PLAYER}")  # spectators cannot die while we set the stage up
        time.sleep(6)  # let the "Chat messages can't be verified" toast clear
        self.hide_hud()

    def hide_hud(self):
        """F1 toggles the HUD; we track it ourselves (it resets only when the client restarts)."""
        if not self.hud_hidden:
            winutil.fake_focus(self.hwnd)
            winutil.press(self.hwnd, "F1")
            self.hud_hidden = True

    def stop(self):
        if self.proc:
            subprocess.run(["taskkill", "/T", "/F", "/PID", str(self.proc.pid)], capture_output=True)
        else:
            hwnd, _ = winutil.find_window("Minecraft")
            if hwnd:
                log("client was started externally: leaving it open")


# --------------------------------------------------------------------------- stage + camera

def fmt(v):
    return f"{v:.3f}".rstrip("0").rstrip(".") if isinstance(v, float) else str(v)


def build_stage(server, floor="light_gray_concrete", walls="gray_concrete"):
    x0, x1, z0, z1 = SX - HALF, SX + HALF, SZ - HALF, SZ + HALF
    top = FLOOR_Y + 17
    server.cmd(f"forceload add {x0} {z0} {x1} {z1}")
    for _ in range(40):
        r = server.cmd(f"fill {x0} {FLOOR_Y} {z0} {x1} {FLOOR_Y} {z1} {floor}")
        if "Successfully" in r or "No blocks" in r:
            break
        time.sleep(1)
    else:
        raise RuntimeError("stage chunks did not load: " + r)
    server.cmd(f"fill {x0 + 1} {FLOOR_Y + 1} {z0 + 1} {x1 - 1} {top} {z1 - 1} air")
    server.cmd(f"fill {x0} {FLOOR_Y + 1} {z0} {x1} {top} {z0} {walls}")
    server.cmd(f"fill {x0} {FLOOR_Y + 1} {z1} {x1} {top} {z1} {walls}")
    server.cmd(f"fill {x0} {FLOOR_Y + 1} {z0} {x0} {top} {z1} {walls}")
    server.cmd(f"fill {x1} {FLOOR_Y + 1} {z0} {x1} {top} {z1} {walls}")
    server.cmd("time set noon")
    server.cmd("weather clear 1000000")
    for rule in ("advance_time", "doDaylightCycle"):
        server.cmd(f"gamerule {rule} false")
    for rule in ("advance_weather", "doWeatherCycle"):
        server.cmd(f"gamerule {rule} false")
    server.cmd("difficulty peaceful")


def marks(scene):
    d = float(scene.get("stage", {}).get("target_distance", 8))
    ox, oy, oz = ORIGIN
    return dict(ox=ox, oy=oy, oz=oz, cx=ox, cy=oy, cz=oz - d / 2, tx=ox, ty=oy, tz=oz + d / 2, d=d)


def camera_pose(cam, m, t=0.0):
    """Return (x, y, z, yaw, pitch) of the *eyes* for camera spec `cam` at progress t in [0, 1]."""
    cam = dict(cam)
    if "pos" in cam:  # raw: coordinates relative to the caster mark
        px, py, pz = cam["pos"]
        eye = (m["cx"] + px, m["cy"] + py, m["cz"] + pz)
        if "look_at" in cam:
            lx, ly, lz = cam["look_at"]
            tgt = (m["cx"] + lx, m["cy"] + ly, m["cz"] + lz)
            dx, dy, dz = tgt[0] - eye[0], tgt[1] - eye[1], tgt[2] - eye[2]
            yaw = math.degrees(math.atan2(-dx, dz))
            pitch = -math.degrees(math.atan2(dy, math.hypot(dx, dz)))
        else:
            yaw, pitch = cam.get("yaw", 0.0), cam.get("pitch", 0.0)
        return (*eye, yaw, pitch)
    p = dict(PRESETS[cam.get("preset", "side")])
    p.update({k: v for k, v in cam.items() if k in ("focus", "az", "el", "dist", "focus_y", "dist_pad")})
    focus = p["focus"]
    fy = p.get("focus_y", 1.1)
    if isinstance(focus, list):
        f = (m["cx"] + focus[0], m["cy"] + focus[1], m["cz"] + focus[2])
    else:
        z = {"caster": m["cz"], "target": m["tz"], "mid": (m["cz"] + m["tz"]) / 2}[focus]
        f = (m["ox"], m["cy"] + fy, z)
    dist = p["dist"] if p["dist"] is not None else max(4.0, (m["d"] + p.get("dist_pad", 4)) / 2.3)
    move = cam.get("move")
    az, el = p["az"], p["el"]
    if move:
        kind = move.get("type")
        if kind == "orbit":
            az += move.get("degrees", 40) * t
        elif kind == "dolly":
            dist += move.get("distance", -1.5) * t
        elif kind == "crane":
            el += move.get("degrees", 15) * t
    a, e = math.radians(az), math.radians(el)
    # forward f=(0,0,1), right r=(-1,0,0)
    off_x = dist * math.cos(e) * (-math.sin(a))
    off_z = dist * math.cos(e) * (-math.cos(a))
    eye = (f[0] + off_x, f[1] + dist * math.sin(e), f[2] + off_z)
    dx, dy, dz = f[0] - eye[0], f[1] - eye[1], f[2] - eye[2]
    yaw = math.degrees(math.atan2(-dx, dz))
    pitch = -math.degrees(math.atan2(dy, math.hypot(dx, dz)))
    # keep camera inside the walls
    lim = HALF - 1.5
    eye = (min(max(eye[0], SX + 0.5 - lim), SX + 0.5 + lim), min(eye[1], FLOOR_Y + 15),
           min(max(eye[2], SZ + 0.5 - lim), SZ + 0.5 + lim))
    return (*eye, yaw, pitch)


CASTER_NBT = "{NoAI:1b,Silent:1b,hide_description:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:[\"rec_stage\",\"rec_caster\"]}"
TARGET_NBT = "{NoAI:1b,Silent:1b,hide_description:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:[\"rec_stage\",\"rec_target\"]}"


def spawn_actors(server, scene, m):
    st = scene.get("stage", {})
    for role, nbt, ent_default, yaw in (("caster", CASTER_NBT, "mannequin", 0), ("target", TARGET_NBT, "villager", 180)):
        spec = st.get(role, ent_default if role == "caster" else ent_default)
        if spec is None or spec is False:
            continue
        if isinstance(spec, str):
            spec = {"type": spec}
        typ = spec.get("type", ent_default)
        extra = spec.get("nbt", "")
        n = nbt[:-1] + ("," + extra if extra else "") + "}"
        pitch = spec.get("pitch", 0)
        server.cmd(f"summon {typ} {fmt(m[role[0] + 'x'])} {fmt(m[role[0] + 'y'])} {fmt(m[role[0] + 'z'])} {n}")
        sel = f"@e[tag=rec_{role},limit=1]"
        server.cmd(f"tp {sel} {fmt(m[role[0] + 'x'])} {fmt(m[role[0] + 'y'])} {fmt(m[role[0] + 'z'])} {yaw} {pitch}")


def expand(cmdline, m):
    vals = {k: fmt(float(v)) for k, v in m.items()}
    vals.update(player=PLAYER, caster="@e[tag=rec_caster,limit=1]", target="@e[tag=rec_target,limit=1]",
                world="world", fy=str(FLOOR_Y + 1))
    return cmdline.format_map(vals)


def cleanup_stage(server):
    ox, oy, oz = ORIGIN
    server.cmd(f"execute positioned {fmt(ox)} {fmt(oy)} {fmt(oz)} run kill @e[type=!player,distance=..40]")
    server.cmd("effect clear @e[type=!player]")


# --------------------------------------------------------------------------- recording

def spawn_camera(server, pose):
    """Invisible item_display used as the camera. The player (spectator) /spectate's it, so mouse/keyboard
    input can never change the shot, and teleport_duration makes the client glide between our tp updates."""
    x, y, z, yaw, pitch = pose
    server.cmd(f"summon item_display {fmt(x)} {fmt(y)} {fmt(z)} "
               f'{{teleport_duration:4,Tags:["rec_stage","rec_cam"],Rotation:[{fmt(yaw)}f,{fmt(pitch)}f]}}')
    server.cmd(f"tp @e[tag=rec_cam,limit=1] {fmt(x)} {fmt(y)} {fmt(z)} {fmt(yaw)} {fmt(pitch)}")
    server.cmd(f"spectate @e[tag=rec_cam,limit=1] {PLAYER}")


def tp_camera(server, pose):
    x, y, z, yaw, pitch = pose
    server.cmd(f"tp @e[tag=rec_cam,limit=1] {fmt(x)} {fmt(y)} {fmt(z)} {fmt(yaw)} {fmt(pitch)}")


class Capture:
    """wgc_capture.py child: Windows Graphics Capture of the Minecraft window -> raw mkv."""

    def __init__(self, hwnd, out):
        uv = shutil.which("uv") or "uv"
        self.p = subprocess.Popen(
            [uv, "run", "--quiet", str(HERE / "wgc_capture.py"), "--hwnd", str(hwnd), "--out", str(out), "--fps", "30"],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True)
        line = self.p.stdout.readline().strip()
        if not line.startswith("READY"):
            raise RuntimeError("capture failed to start: " + line)

    def stop(self):
        try:
            self.p.stdin.write("\n")
            self.p.stdin.flush()
        except OSError:
            pass
        self.p.wait(timeout=60)


def run_scene(scene, server, client, keep_frames=False):
    sid = scene["id"]
    log(f"=== scene {sid}")
    m = marks(scene)
    cam = scene.get("camera", {"preset": "side"})
    out_gif = (REPO / scene.get("gif", f"wiki/gifs/{sid}.gif")).resolve()
    out_gif.parent.mkdir(parents=True, exist_ok=True)
    tmp = HERE / ".tmp"
    tmp.mkdir(exist_ok=True)
    raw = tmp / f"{sid}.mkv"

    cleanup_stage(server)
    server.cmd(f"gamemode spectator {PLAYER}")
    server.cmd(f"tp {PLAYER} {fmt(m['ox'])} {fmt(m['oy'] + 2)} {fmt(m['oz'])}")
    spawn_actors(server, scene, m)
    spawn_camera(server, camera_pose(cam, m, 0))
    for c in scene.get("setup", []):
        r = server.cmd(expand(c, m))
        log("setup:", c, "->", r[:100])
    client.hide_hud()
    time.sleep(float(scene.get("settle", 3.0)))  # chunks, entities, resource pack models spawn in

    cap = Capture(client.hwnd, raw)
    pre = float(scene.get("pre_roll", 0.8))
    duration = float(scene.get("duration", 4.0))
    moving = bool(cam.get("move"))
    t0 = time.time()
    stop_move = threading.Event()

    def mover():
        while not stop_move.is_set():
            prog = min(1.0, (time.time() - t0) / max(0.1, pre + duration))
            tp_camera(server, camera_pose(cam, m, prog))
            time.sleep(0.1)

    mt = None
    if moving:
        mt = threading.Thread(target=mover, daemon=True)
        mt.start()

    time.sleep(pre)
    for step in scene.get("cast", []):
        if isinstance(step, dict) and "wait" in step:
            time.sleep(float(step["wait"]))
        else:
            c = step["cmd"] if isinstance(step, dict) else step
            r = server.cmd(expand(c, m))
            log("cast:", c, "->", r[:100])
    remaining = (t0 + pre + duration) - time.time()
    if remaining > 0:
        time.sleep(remaining)
    stop_move.set()
    if mt:
        mt.join()
    cap.stop()

    for c in scene.get("cleanup", []):
        server.cmd(expand(c, m))
    cleanup_stage(server)

    to_gif(raw, out_gif, scene)
    if keep_frames:
        frames = out_gif.with_suffix("")
        frames.mkdir(exist_ok=True)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(out_gif), "-vf", "fps=2",
                        str(frames / "f%02d.png")])
    raw.unlink(missing_ok=True)
    log(f"-> {out_gif} ({out_gif.stat().st_size / 1024:.0f} KiB)")
    return out_gif


def to_gif(raw, out_gif, scene):
    fps = int(scene.get("fps", 18))
    width = int(scene.get("width", 480))
    colors = int(scene.get("colors", 160))
    limit = float(scene.get("max_mb", 3.0)) * 1024 * 1024
    trim = float(scene.get("trim_start", 0.1))
    for attempt in range(5):
        vf = (f"fps={fps},scale={width}:-1:flags=lanczos,split[a][b];"
              f"[a]palettegen=max_colors={colors}:stats_mode=diff[p];"
              f"[b][p]paletteuse=dither=bayer:bayer_scale=5:diff_mode=rectangle")
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-ss", str(trim), "-i", str(raw),
                        "-filter_complex", vf, "-loop", "0", str(out_gif)], check=True)
        if out_gif.stat().st_size <= limit:
            return
        fps, width, colors = max(10, fps - 3), int(width * 0.88), max(64, colors - 32)
        log(f"gif too big ({out_gif.stat().st_size / 1e6:.1f} MB), retrying fps={fps} width={width}")


# --------------------------------------------------------------------------- main

def load_scenes(path):
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    return data["scenes"] if isinstance(data, dict) else data


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("scenes", nargs="*", help="scene ids, or 'all'")
    ap.add_argument("--scenes-file", default=str(HERE / "scenes.json"))
    ap.add_argument("--no-launch", action="store_true", help="reuse the running server and client")
    ap.add_argument("--keep-open", action="store_true", help="leave server + client running afterwards")
    ap.add_argument("--frames", action="store_true", help="also dump a PNG every 0.5 s next to the gif")
    ap.add_argument("--list", action="store_true")
    args = ap.parse_args()

    scenes = load_scenes(args.scenes_file)
    if args.list or not args.scenes:
        for s in scenes:
            print(s["id"], "-", s.get("title", ""))
        return 0
    wanted = scenes if "all" in args.scenes else [s for s in scenes if s["id"] in args.scenes]
    missing = set(args.scenes) - {s["id"] for s in scenes} - {"all"}
    if missing:
        print("unknown scene(s):", ", ".join(sorted(missing)))
        return 2

    server, client = Server(), Client()
    try:
        if args.no_launch:
            server.rc = connect_rcon(timeout=5)
            client.hwnd, client.title = winutil.find_window("Minecraft")
            if not client.hwnd:
                raise RuntimeError("--no-launch: no Minecraft window")
            winutil.park(client.hwnd, RES_W, RES_H)
        else:
            server.start()
            client.start(server)
        build_stage(server)
        for sc in wanted:
            run_scene(sc, server, client, keep_frames=args.frames)
        return 0
    finally:
        if not args.keep_open and not args.no_launch:
            log("shutting down client and server")
            client.stop()
            server.stop()


if __name__ == "__main__":
    sys.exit(main())
