#!/usr/bin/env python3
"""BetterModelsSpells integration tests on a real headless Paper server (no Minecraft client).

    uv run tools/integration/run_tests.py                     # start server, run everything, stop server
    uv run tools/integration/run_tests.py bm_fireball hc_glacier
    uv run tools/integration/run_tests.py --no-launch         # reuse a server that is already running
    uv run tools/integration/run_tests.py --list

See tools/integration/README.md. Stdlib only. Casting is done with `ms cast as <entity> <spell>` over RCON on a
mannequin (caster) and a villager (target), never with a real player.
"""
import argparse
import json
import os
import re
import shutil
import socket
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parent.parent
RUN = REPO / "run"
sys.path.insert(0, str(REPO / "tools" / "recorder"))
import rcon as rconmod  # noqa: E402
sys.path.insert(0, str(HERE))
import bot as botmod  # noqa: E402

RCON_PORT = 25575
RCON_PASSWORD = "recorder"  # same as the recorder, so a recorder server can be reused with --no-launch
OUT_DIR = REPO / "build" / "integration"
TEST_YAML_SRC = HERE / "MagicSpells"  # copied into run/plugins/MagicSpells at run time
EXAMPLE_YAMLS = sorted((REPO / "examples" / "MagicSpells").glob("spells-*.yml"))

# Arena: closed box high in the sky, away from the recorder stage (1000, 1000).
AX, AZ, FY = 2000, 2000, 200
HALF = 11
CASTER_POS = (AX + 0.5, FY + 1, AZ - 3.5)
TARGET_POS = (AX + 0.5, FY + 1, AZ + 4.5)
BOT_NAME = "ITBot"
BOT_POS = (AX + 0.5, FY + 3, AZ - 8.5)
SEL_CASTER = "@e[tag=it_caster,limit=1]"
SEL_TARGET = "@e[tag=it_target,limit=1]"
SEL_GOLEM = "@e[type=iron_golem,limit=1]"
SELECTORS = {"caster": SEL_CASTER, "target": SEL_TARGET, "golem": SEL_GOLEM}
ARENA_CENTER = f"{AX} {FY + 5} {AZ}"
# WARN lines of our three plugins that are expected (known, harmless).
ALLOWED_WARNS = re.compile(
    r"Need help\? Check out our discord|"
    r"LONG SPELL LOAD TIME|Loaded in \d+ ?ms|no_such_bone_xyz")
ARENA_DISPLAYS = f"@e[type=item_display,x={AX},y={FY + 5},z={AZ},distance=..30]"

NOISE = re.compile(r"hasn't been declared|LONG SPELL LOAD TIME", re.I)  # never failures
RELEVANT = re.compile(r"betterModelsSpells|magicspells|bettermodel|kr\.toxicity|fr\.phylisium|nisovin", re.I)
HEADER = re.compile(r"^\[\d\d:\d\d:\d\d\] \[([^\]]*)/([A-Z]+)\]")


def log(*a):
    print("[it]", *a, flush=True)


def strip_fmt(s):
    return re.sub(r"§.", "", s)


def port_open(port, host="127.0.0.1"):
    try:
        with socket.create_connection((host, port), timeout=1):
            return True
    except OSError:
        return False


# --------------------------------------------------------------------------- server log

class ServerLog:
    def __init__(self):
        self.path = RUN / "logs" / "latest.log"

    def size(self):
        try:
            return self.path.stat().st_size
        except OSError:
            return 0

    def read(self, offset=0):
        """Entries (header line + continuation lines joined) written after byte `offset`."""
        try:
            with open(self.path, "rb") as f:
                if f.seek(0, 2) < offset:
                    offset = 0  # rotated
                f.seek(offset)
                text = f.read().decode("utf-8", "replace")
        except OSError:
            return []
        entries = []
        for line in text.splitlines():
            if HEADER.match(line):
                entries.append(line)
            elif entries:
                entries[-1] += "\n" + line
            else:
                entries.append(line)
        return entries

    @staticmethod
    def problems(entries):
        """ERROR/SEVERE entries or stacktraces that mention our plugins. -> (errors, warnings)."""
        errors, warns = [], []
        for e in entries:
            if NOISE.search(e):
                continue
            m = HEADER.match(e)
            level = m.group(2) if m else ""
            trace = "Exception" in e or "\n\tat " in e or "\nCaused by" in e
            if (level in ("ERROR", "SEVERE", "FATAL") or trace) and RELEVANT.search(e):
                errors.append(e)
            elif level == "WARN" and re.search(r"\[(MagicSpells|BetterModel|BetterModelsSpells)\]", e):
                warns.append(e)
        return errors, warns


# --------------------------------------------------------------------------- server

class Server:
    def __init__(self, launch):
        self.launch = launch
        self.proc = None
        self.rc = None
        self.installed = []
        self.log = ServerLog()
        self.bot = None

    def game_port(self):
        props = RUN / "server.properties"
        if props.exists():
            m = re.search(r"^server-port=(\d+)", props.read_text(encoding="utf-8"), re.M)
            if m:
                return int(m.group(1))
        return 25565

    def ensure_bot(self):
        """A headless viewer: BetterModel only ticks models (and ends their animations) while a player tracks them."""
        if self.bot is None or self.bot.closed.is_set():
            self.bot = botmod.Bot(name=BOT_NAME, port=self.game_port())
            self.bot.start()
            for _ in range(40):
                if BOT_NAME in self.cmd("list"):
                    break
                time.sleep(0.5)
        self.cmd(f"gamemode spectator {BOT_NAME}")
        bx, by, bz = BOT_POS
        self.cmd(f"tp {BOT_NAME} {f(bx)} {f(by)} {f(bz)} 0 10")

    def ensure_properties(self):
        props = RUN / "server.properties"
        want = {
            "online-mode": "false", "enable-rcon": "true", "rcon.password": RCON_PASSWORD,
            "rcon.port": str(RCON_PORT), "spawn-protection": "0", "difficulty": "peaceful",
            "enforce-secure-profile": "false", "view-distance": "6", "simulation-distance": "6",
            "max-tick-time": "-1",
        }
        RUN.mkdir(exist_ok=True)
        lines = props.read_text(encoding="utf-8").splitlines() if props.exists() else []
        seen, out = set(), []
        for ln in lines:
            k = ln.split("=", 1)[0]
            if k in want:
                out.append(f"{k}={want[k]}")
                seen.add(k)
            else:
                out.append(ln)
        out += [f"{k}={v}" for k, v in want.items() if k not in seen]
        props.write_text("\n".join(out) + "\n", encoding="utf-8")

    def install_test_yaml(self):
        dst_dir = RUN / "plugins" / "MagicSpells"
        dst_dir.mkdir(parents=True, exist_ok=True)
        for f in TEST_YAML_SRC.glob("*.yml"):
            dst = dst_dir / f.name
            shutil.copyfile(f, dst)
            self.installed.append(dst)

    def uninstall_test_yaml(self):
        for f in self.installed:
            try:
                f.unlink()
            except OSError:
                pass
        self.installed = []

    def connect(self, timeout):
        end = time.time() + timeout
        while True:
            try:
                return rconmod.Rcon(port=RCON_PORT, password=RCON_PASSWORD).connect()
            except (OSError, rconmod.RconError):
                if self.proc and self.proc.poll() is not None:
                    raise RuntimeError(f"server process exited early (code {self.proc.returncode}), "
                                       f"see {RUN / 'integration-gradle.log'}")
                if time.time() >= end:
                    raise
                time.sleep(2)

    def start(self):
        self.install_test_yaml()
        if self.launch:
            if port_open(RCON_PORT):
                raise RuntimeError(f"RCON port {RCON_PORT} already open: a server is running. "
                                   "Stop it, or pass --no-launch to test it.")
            self.ensure_properties()
            log("starting gradlew runServer ...")
            gradlew = str(REPO / ("gradlew.bat" if os.name == "nt" else "gradlew"))
            logf = open(RUN / "integration-gradle.log", "w")
            self.proc = subprocess.Popen([gradlew, "runServer"], cwd=REPO, stdin=subprocess.PIPE,
                                         stdout=logf, stderr=subprocess.STDOUT)
            self.rc = self.connect(900)
        else:
            self.rc = self.connect(5)
        log("RCON connected")

    def cmd(self, c):
        try:
            return strip_fmt(self.rc.command(c))
        except (OSError, rconmod.RconError):
            self.rc = self.connect(20)
            return strip_fmt(self.rc.command(c))

    def wait_ready(self, timeout=300):
        end = time.time() + timeout
        while time.time() < end:
            txt = "\n".join(self.log.read(0))
            if re.search(r"Done \([\d.,]+s\)!", txt) and "[BetterModel] Plugin is loaded" in txt:
                time.sleep(3)  # async model loading
                return
            time.sleep(1)
        raise RuntimeError("server never printed 'Done' + BetterModel loaded")

    def stop(self):
        if self.bot:
            self.bot.stop()
        try:
            if self.rc:
                self.cmd("stop")
        except Exception:
            pass
        if self.proc:
            try:
                self.proc.wait(timeout=120)
            except subprocess.TimeoutExpired:
                log("server did not stop in 120 s: killing the process tree we started")
                subprocess.run(["taskkill", "/T", "/F", "/PID", str(self.proc.pid)], capture_output=True)
        self.uninstall_test_yaml()


# --------------------------------------------------------------------------- results

class Result:
    def __init__(self, name, group):
        self.name, self.group = name, group
        self.status = "PASS"
        self.details = []
        self.problems = []
        self.warnings = []
        self.seconds = 0.0

    def fail(self, msg):
        self.status = "FAIL"
        self.problems.append(msg)
        self.details.append("FAIL: " + msg)

    def skip(self, msg):
        self.status = "SKIP"
        self.details.append(msg)

    def note(self, msg):
        self.details.append(msg)


# --------------------------------------------------------------------------- arena + observation

def f(v):
    return f"{v:.2f}".rstrip("0").rstrip(".") if isinstance(v, float) else str(v)


class Arena:
    def __init__(self, server):
        self.s = server

    def build(self):
        s = self.s
        x0, x1, z0, z1 = AX - HALF - 1, AX + HALF + 1, AZ - HALF - 1, AZ + HALF + 1
        s.cmd(f"forceload add {x0} {z0} {x1} {z1}")
        r = ""
        for _ in range(60):
            r = s.cmd(f"fill {x0} {FY} {z0} {x1} {FY} {z1} light_gray_concrete")
            if "Successfully" in r or "No blocks" in r:
                break
            time.sleep(1)
        else:
            raise RuntimeError("arena chunks did not load: " + r)
        top = FY + 14
        for a in (f"{x0} {FY + 1} {z0} {x1} {top} {z0}", f"{x0} {FY + 1} {z1} {x1} {top} {z1}",
                  f"{x0} {FY + 1} {z0} {x0} {top} {z1}", f"{x1} {FY + 1} {z0} {x1} {top} {z1}"):
            s.cmd(f"fill {a} gray_concrete")
        s.cmd("time set noon")
        s.cmd("weather clear 1000000")
        s.cmd("gamerule advance_time false")
        s.cmd("gamerule advance_weather false")
        s.cmd("difficulty peaceful")

    def reset(self, target=True, pitch=0):
        s = self.s
        s.cmd(f"execute positioned {ARENA_CENTER} run kill @e[type=!player,distance=..40]")
        s.cmd(f"fill {AX - HALF} {FY + 1} {AZ - HALF} {AX + HALF} {FY + 14} {AZ + HALF} air")
        nbt = "{NoAI:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:[\"it_stage\",\"%s\"]}"
        cx, cy, cz = CASTER_POS
        s.cmd(f"summon mannequin {f(cx)} {f(cy)} {f(cz)} " + nbt % "it_caster")
        s.cmd(f"tp {SEL_CASTER} {f(cx)} {f(cy)} {f(cz)} 0 {pitch}")
        if target:
            tx, ty, tz = TARGET_POS
            s.cmd(f"summon villager {f(tx)} {f(ty)} {f(tz)} " + nbt % "it_target")
            s.cmd(f"tp {SEL_TARGET} {f(tx)} {f(ty)} {f(tz)} 180 0")
        s.ensure_bot()
        time.sleep(0.3)

    # --- observation primitives
    def count(self, selector):
        r = self.s.cmd(f"execute if entity {selector}")
        m = re.search(r"count: (\d+)", r)
        if m:
            return int(m.group(1))
        return 1 if "passed" in r.lower() else 0

    def displays(self):
        return self.count(ARENA_DISPLAYS)

    def displays_near(self, x, y, z, radius=3.0):
        return self.count(f"@e[type=item_display,x={f(x)},y={f(y)},z={f(z)},distance=..{radius}]")

    def probe(self, key, who):
        """Cast `it_probe_<key>` as the entity: it tags the entity `it_has_<key>` when its condition holds."""
        sel = SELECTORS[who]
        if self.count(sel) == 0:
            return False
        s = self.s
        s.cmd(f"tag {sel} add it_subj")
        s.cmd(f"ms cast as @e[tag=it_subj,limit=1] it_probe_{key}")
        hit = self.count(f"@e[tag=it_subj,tag=it_has_{key}]") > 0
        s.cmd(f"tag @e[tag=it_subj] remove it_has_{key}")
        s.cmd("tag @e[tag=it_subj] remove it_subj")
        return hit

    def has_model(self, model, who):
        return self.probe(model, who)

    def cast(self, spell, who="caster"):
        return self.s.cmd(f"ms cast as {SELECTORS[who]} {spell}")

    def blocks_present(self, block, box):
        """Scan a box with `execute if block` (coarse grid, step 1)."""
        (x0, y0, z0), (x1, y1, z1) = box
        n = 0
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    if "passed" in self.s.cmd(f"execute if block {x} {y} {z} {block}").lower():
                        n += 1
        return n


# --------------------------------------------------------------------------- generic spell cases
# Keys: target (villager present), pre [(spell, wait)], watch (seconds sampled after the cast),
#       displays (item_display entities must be seen), models [(model, who)] (hasmodel probe must hit),
#       pitch (caster looks down: location-targeted spells need a floor within range),
#       anims [(model, animation, who)] (modelanimation probe must hit while watching, and be gone at the end),
#       pre_present [(probe key, who)] (must hold after `pre`), absent_after_watch [(probe key, who)],
#       keep_models (models are checked as seen but not for removal: their lifetime is covered elsewhere),
#       displays_high (a display must be seen at least 1.5 blocks above the caster's feet),
#       visual (reason: the effect is only visible; the cast must run clean, the result is then SKIP),
#       note (free text added to the details),
#       toggle_off (cast again, then everything must be gone) | gone (seconds: gone within N s of the cast),
#       post [(spell, wait)] (cleanup casts before the final "gone" check), cast_who.

SPECS = {
    # ---- spells-bettermodel.yml
    "bm_fireball": dict(target=True, watch=4, displays=True, gone=14),
    "bm_meteor": dict(target=True, watch=3.5, displays=True, gone=14),
    "bm_ember_shield": dict(target=True, watch=3, displays=True, toggle_off=True),
    "bm_golem": dict(watch=2, models=[("golem", "caster")], toggle_off=True),
    "bm_golem_smash": dict(pre=[("bm_golem", 1.5)], watch=3, displays=True, models=[("golem", "caster")],
                           post=[("bm_golem", 1.0)], gone=10),
    "bm_petrify": dict(target=True, watch=2, models=[("golem", "target")], gone=16),
    "bm_summon_golem": dict(pitch=25, watch=4, models=[("golem", "golem")], gone=40),
    "bm_stone_disguise": dict(watch=2, models=[("golem", "caster")], toggle_off=True),
    # ---- spells-todoroki.yml
    "hc_ice_wave": dict(target=True, watch=3, displays=True, gone=14),
    "hc_icicle_volley": dict(target=True, watch=4, displays=True, gone=14),
    "hc_glacier": dict(target=True, watch=3, models=[("glacier", "caster")], blocks=("ice", 6.0), gone=12),
    "hc_ice_slide": dict(target=True, watch=3, models=[("ice_spike", "caster")], gone=10),
    "hc_flame_wall": dict(target=True, watch=2.5, models=[("fire_wall", "caster")], gone=10),
    "hc_phosphor": dict(target=True, watch=2, models=[("fire_jet", "caster")], gone=10),
    "hc_jet_burn": dict(target=True, watch=2, models=[("fire_jet", "caster"), ("flame_burst", "caster")], gone=10),
    "hc_flashfreeze": dict(target=True, watch=3.5, models=[("heatwave", "caster")], gone=14),
    # ---- spells-features.yml (the golem form is applied first by bmf_golem_on, 40 s: removal is covered by it_modelspell_short)
    "bmf_golem_on": dict(watch=2, models=[("golem", "caster")], keep_models=True),
    "bmf_golem_roar": dict(pre=[("bmf_golem_on", 1.5)], watch=1.5, anims=[("golem", "roar", "caster")],
                           keep_models=True, gone=10),
    "bmf_golem_walk": dict(pre=[("bmf_golem_on", 1.5)], watch=1.5, anims=[("golem", "walk", "caster")],
                           post=[("bmf_golem_stop", 1.0)], keep_models=True, gone=8),
    "bmf_golem_stop": dict(pre=[("bmf_golem_on", 1.5), ("bmf_golem_walk", 1.0)],
                           pre_present=[("anim_golem_walk", "caster")], watch=1.0,
                           absent_after_watch=[("anim_golem_walk", "caster")], keep_models=True),
    "bmf_golem_glow": dict(pre=[("bmf_golem_on", 1.5)], watch=1.5, models=[("golem", "caster")], keep_models=True,
                           visual="ModelLookSpell tint/glow/hide-bones and their restore after `duration` cannot be "
                                  "read from the server; only checked: the cast runs without errors and keeps the model"),
    "bmf_head_flame": dict(pre=[("bmf_golem_on", 1.5)], watch=2, displays=True, displays_high=True,
                           keep_models=True, gone=8),
    "bmf_grow_glacier": dict(watch=3, displays=True, gone=14,
                             note="scale-from/to/time is applied to the bones by packets: only the display and its "
                                  "`duration: 160` removal are verified, not the growth itself"),
    "bmf_roar_if_golem": dict(pre=[("bmf_golem_on", 1.5)], watch=1, keep_models=True,
                              visual="the effect (title) and the cooldown are not observable server-side; the "
                                     "conditions themselves are asserted by the 'conditions' test"),
}

SKIPS = {
    "bm_golem_ride": "passive `modelinteract`: needs a real player right-clicking the hitbox (RCON cannot send clicks)",
    "bm_golem_weakpoint": "passive `modelhit`: needs a real player damaging the hitbox (RCON cannot send attacks)",
    "bm_kit": "ConjureSpell gives items to a player inventory: needs a real player",
    "hc_kit": "ConjureSpell gives items to a player inventory: needs a real player",
    "bmf_private_spike": "`visible-to: caster`: only observable from a client receiving (or not) the packets; the bot "
                         "is no caster and the mannequin caster is no player, so there is nothing to check",
}
# Magic items (`right-click-cast-item` / `left-click-cast-item`) are not tested at all: the spells are cast directly.
GROUP = {"bmf_": "spells-features", "bm_": "spells-bettermodel", "hc_": "spells-todoroki"}


def group_of(name):
    for p, g in GROUP.items():
        if name.startswith(p):
            return g
    return "integration"


def discover_example_spells():
    """Castable (non helper) top-level spells in the example files, via a light text scan (no PyYAML)."""
    found = []
    for path in EXAMPLE_YAMLS:
        key = None
        block = []
        def flush():
            if key and any("spell-class" in b for b in block) and not any(re.match(r"\s+helper-spell:\s*true", b) for b in block):
                found.append(key)
        for line in path.read_text(encoding="utf-8").splitlines():
            m = re.match(r"^([A-Za-z0-9_]+):\s*(&[\w-]+\s*|\*[\w-]+\s*)?(#.*)?$", line)
            if m:
                flush()
                key, block = m.group(1), []
            else:
                block.append(line)
        flush()
    return [s for s in found if s not in ("magic-items", "fx_anchors")]


def run_spec(ctx, name, spec, res):
    a = ctx.arena
    a.reset(target=spec.get("target", False), pitch=spec.get("pitch", 0))
    mark = ctx.server.log.size()
    for sp, wait in spec.get("pre", []):
        a.cast(sp)
        time.sleep(wait)
    for key, who in spec.get("pre_present", []):
        if not a.probe(key, who):
            res.fail(f"precondition: '{key}' not present on {who} before the cast")
    t0 = time.time()
    resp = a.cast(name)
    res.note(f"cast response: {resp.strip()[:120] or '(empty)'}")
    if re.search(r"unknown|not found|no such|don't know|cannot|can't", resp, re.I):
        res.fail(f"cast refused: {resp.strip()[:160]}")

    max_disp, seen = 0, set()
    block_seen = 0
    high_seen = False
    block_box = ((AX - 5, FY + 1, AZ - 3), (AX + 5, FY + 5, AZ + 3))
    while time.time() - t0 < spec.get("watch", 3):
        max_disp = max(max_disp, a.displays())
        for m, who in spec.get("models", []):
            if (m, who) not in seen and a.has_model(m, who):
                seen.add((m, who))
        for m, an, who in spec.get("anims", []):
            if (m, an, who) not in seen and a.probe(f"anim_{m}_{an}", who):
                seen.add((m, an, who))
        if spec.get("displays_high") and not high_seen:
            cx, cy, cz = CASTER_POS
            high_seen = a.count(f"@e[type=item_display,x={f(cx - 4)},y={f(cy + 1.5)},z={f(cz - 4)},dx=8,dy=8,dz=8]") > 0
        if "blocks" in spec and not block_seen and time.time() - t0 > 0.7:
            block_seen = a.blocks_present(spec["blocks"][0], block_box)
        time.sleep(0.1)

    if spec.get("displays"):
        if max_disp > 0:
            res.note(f"item_display peak: {max_disp}")
        else:
            res.fail("no item_display entity ever seen: the model did not spawn")
    for m, who in spec.get("models", []):
        if (m, who) in seen:
            res.note(f"model '{m}' seen on {who}")
        else:
            res.fail(f"model '{m}' never seen on {who} (hasmodel probe)")
    for m, an, who in spec.get("anims", []):
        if (m, an, who) in seen:
            res.note(f"animation '{an}' of '{m}' seen on {who}")
        else:
            res.fail(f"animation '{an}' of '{m}' never seen on {who} (modelanimation probe)")
    if spec.get("displays_high"):
        if high_seen:
            res.note("a display was seen at least 1.5 blocks above the caster's feet (bone position)")
        else:
            res.fail("no display above the caster's feet: `bone` did not place the model on the head bone")
    for key, who in spec.get("absent_after_watch", []):
        if a.probe(key, who):
            res.fail(f"'{key}' still present on {who} after the cast")
        else:
            res.note(f"'{key}' absent on {who} after the cast")
    if "blocks" in spec:
        if block_seen:
            res.note(f"{spec['blocks'][0]} blocks placed: {block_seen}")
        else:
            res.fail(f"no {spec['blocks'][0]} block found in {block_box}")

    def everything_gone():
        if a.displays() > 0:
            return "item_display entities remain"
        if not spec.get("keep_models"):
            for m, who in spec.get("models", []):
                if a.has_model(m, who):
                    return f"model '{m}' still on {who}"
        for m, an, who in spec.get("anims", []):
            if a.probe(f"anim_{m}_{an}", who):
                return f"animation '{an}' still playing on {who}"
        if "blocks" in spec and a.blocks_present(spec["blocks"][0], block_box) > 0:
            return f"{spec['blocks'][0]} blocks remain"
        return None

    if spec.get("toggle_off"):
        a.cast(name)
        time.sleep(1.5)
        left = everything_gone()
        res.note("toggle off: everything gone" if not left else "")
        if left:
            res.fail(f"after toggling off: {left}")
    else:
        for sp, wait in spec.get("post", []):
            a.cast(sp)
            time.sleep(wait)
        deadline = t0 + spec.get("gone", 12)
        left = everything_gone()
        while left and time.time() < deadline:
            time.sleep(0.5)
            left = everything_gone()
        if left:
            res.fail(f"not gone {spec.get('gone', 12)} s after the cast: {left}")
        else:
            res.note(f"all gone {time.time() - t0:.1f} s after the cast")
    if spec.get("note"):
        res.note(spec["note"])
    check_log(ctx, mark, res)
    if spec.get("visual") and res.status == "PASS":
        res.status = "SKIP"
        res.details.append("visual only: " + spec["visual"])


def check_log(ctx, mark, res):
    time.sleep(0.6)
    errors, warns = ServerLog.problems(ctx.server.log.read(mark))
    for e in errors:
        res.fail("server log: " + e.strip().splitlines()[0][:200] + (" ..." if "\n" in e else ""))
        res.note(e.strip()[:1500])
    res.warnings += [w.strip() for w in warns]


# --------------------------------------------------------------------------- custom cases

def case_startup(ctx, res):
    s = ctx.server
    entries = s.log.read(0)
    text = "\n".join(entries)
    if "[BetterModelsSpells] Enabling BetterModelsSpells" not in text:
        res.fail("no 'Enabling BetterModelsSpells' line in the server log")
    if re.search(r"Error occurred while enabling BetterModelsSpells|Disabling BetterModelsSpells", text):
        res.fail("BetterModelsSpells failed to enable / got disabled")
    plugins = s.cmd("plugins")
    res.note("plugins: " + plugins.replace("\n", " ")[:300])
    if "BetterModelsSpells" not in plugins:
        res.fail("BetterModelsSpells missing from `plugins`")
    errors, warns = ServerLog.problems(entries)
    for e in errors:
        res.fail("startup log: " + e.strip().splitlines()[0][:200])
        res.note(e.strip()[:1500])
    res.warnings += [w.strip() for w in warns]
    for w in warns:
        if not ALLOWED_WARNS.search(w):
            res.fail("unexpected load warning: " + w.strip()[:220])
    m = re.search(r"spells loaded: (\d+)", text)
    res.note(f"MagicSpells spells loaded: {m.group(1) if m else '?'}")
    return None


def case_reload(ctx, res):
    s = ctx.server
    mark = s.log.size()
    r = s.cmd("ms reload")
    res.note(f"ms reload -> {r.strip()[:120] or '(empty)'}")
    time.sleep(6)
    entries = s.log.read(mark)
    if not any("spells loaded" in e for e in entries):
        res.fail("no 'spells loaded' line after `ms reload`")
    errors, warns = ServerLog.problems(entries)
    for e in errors:
        res.fail("reload log: " + e.strip().splitlines()[0][:200])
        res.note(e.strip()[:1500])
    res.warnings += [w.strip() for w in warns]
    for w in warns:
        if not ALLOWED_WARNS.search(w):
            res.fail("unexpected reload warning: " + w.strip()[:220])


def case_follow(ctx, res, pinned):
    """ModelEffect `follow`: teleport the caster 8 blocks away 0.7 s after the cast and see where the display is."""
    a = ctx.arena
    a.reset(target=False)
    mark = ctx.server.log.size()
    spell = "it_follow_pinned" if pinned else "it_follow_default"
    cx, cy, cz = CASTER_POS
    bx, bz = cx + 8, cz
    a.cast(spell)
    time.sleep(0.7)
    near_a = a.displays_near(cx, cy, cz)
    total = a.displays()
    res.note(f"before teleport: {near_a} display(s) at the caster, {total} in the arena")
    if near_a == 0:
        res.fail("no display spawned at the caster")
    ctx.server.cmd(f"tp {SEL_CASTER} {f(bx)} {f(cy)} {f(bz)}")
    time.sleep(1.0)
    at_old, at_new = a.displays_near(cx, cy, cz), a.displays_near(bx, cy, bz)
    res.note(f"after teleport: {at_old} at the old spot, {at_new} at the new spot")
    if pinned:
        if at_old < 1 or at_new != 0:
            res.fail(f"follow:false must stay at the cast location (old={at_old}, new={at_new})")
    else:
        if at_new < 1 or at_old != 0:
            res.fail(f"default follow must move with the caster (old={at_old}, new={at_new})")
    check_log(ctx, mark, res)


def case_duration_effect(ctx, res):
    a = ctx.arena
    a.reset(target=False)
    mark = ctx.server.log.size()
    a.cast("it_effect_duration")
    time.sleep(0.8)
    if a.displays() < 1:
        res.fail("display not spawned")
    time.sleep(2.0)  # duration 40 ticks = 2 s, now at ~2.8 s
    left = a.displays()
    if left:
        res.fail(f"effect `duration: 40` ticks but {left} display(s) still present after ~2.8 s")
    check_log(ctx, mark, res)


def case_modelspell_duration(ctx, res):
    a = ctx.arena
    a.reset(target=False)
    mark = ctx.server.log.size()
    a.cast("it_modelspell_short")
    time.sleep(1.0)
    if not a.has_model("golem", "caster"):
        res.fail("ModelSpell did not apply the golem model")
    time.sleep(3.5)  # duration 60 ticks = 3 s
    if a.has_model("golem", "caster"):
        res.fail("ModelSpell `duration: 60` but the model is still on the caster after ~4.5 s")
    check_log(ctx, mark, res)


def case_disguise_expiry(ctx, res):
    a = ctx.arena
    a.reset(target=False)
    mark = ctx.server.log.size()
    a.cast("it_disguise_short")
    time.sleep(1.0)
    if not a.has_model("golem", "caster"):
        res.fail("ModelBuffSpell did not apply the golem model")
    time.sleep(3.8)  # duration 3 s
    if a.has_model("golem", "caster"):
        res.fail("ModelBuffSpell `duration: 3` but the model is still on the caster after ~4.8 s")
    check_log(ctx, mark, res)


def case_conditions(ctx, res):
    """hasbone / modelanimation conditions through probe spells (see MagicSpells/spells-integration.yml)."""
    a = ctx.arena
    a.reset(target=False)
    mark = ctx.server.log.size()
    if a.probe("bone_golem_head", "caster"):
        res.fail("hasbone golem:head true on an entity without any model")
    a.cast("bmf_golem_on")
    time.sleep(1.5)
    for key, expect in (("bone_golem_head", True), ("bone_golem_h_head", True), ("bone_golem_upper", True),
                        ("bone_golem_bogus", False), ("anim_golem_roar", False)):
        got = a.probe(key, "caster")
        res.note(f"{key}: {got}")
        if got != expect:
            res.fail(f"condition probe '{key}' is {got}, expected {expect}")
    a.cast("bmf_golem_roar")
    time.sleep(0.4)
    if not a.probe("anim_golem_roar", "caster"):
        res.fail("modelanimation golem:roar false right after bmf_golem_roar")
    if a.probe("anim_golem_walk", "caster"):
        res.fail("modelanimation golem:walk true while only roar was played")
    end = time.time() + 10
    while a.probe("anim_golem_roar", "caster") and time.time() < end:
        time.sleep(0.5)
    if a.probe("anim_golem_roar", "caster"):
        res.fail("modelanimation golem:roar still true 10 s after the roar")
    check_log(ctx, mark, res)


def bms(ctx, sub):
    """Run /bms <sub> as console, positioned in the arena (so `test` spawns next to the bot)."""
    return ctx.server.cmd(f"execute positioned {AX}.5 {FY + 1} {AZ}.5 run bms {sub}").strip()


def case_bms_version(ctx, res):
    mark = ctx.server.log.size()
    r = bms(ctx, "version")
    res.note(f"/bms version -> {r[:200] or '(empty)'}")
    if not r:
        res.skip("RCON returned no output for /bms version")
        return
    m = re.search(r"BetterModelsSpells (\S+) \| BetterModel (\S+) \| MagicSpells (\S+)", r)
    if not m:
        res.fail(f"unexpected /bms version output: {r[:160]}")
    elif "not installed" in r:
        res.fail("a plugin is reported as not installed: " + r)
    else:
        gp = (REPO / "gradle.properties")
        want = re.search(r"^version\s*=\s*(\S+)", gp.read_text(encoding="utf-8"), re.M) if gp.exists() else None
        if want and want.group(1) != m.group(1):
            res.note(f"plugin version {m.group(1)} differs from gradle.properties {want.group(1)}")
    check_log(ctx, mark, res)


def tracker_count(text):
    m = re.search(r"(\d+) tracked tracker", text)
    return int(m.group(1)) if m else None


def case_bms_list_clear(ctx, res):
    a = ctx.arena
    a.reset(target=False)
    mark = ctx.server.log.size()
    bms(ctx, "clear")
    base = bms(ctx, "list")
    res.note(f"/bms list (after clear) -> {base[:120] or '(empty)'}")
    if not base:
        res.skip("RCON returned no output for /bms list")
        return
    if tracker_count(base) != 0:
        res.fail(f"/bms list after /bms clear should report 0 trackers: {base[:160]}")
    r = bms(ctx, "test golem")
    res.note(f"/bms test golem -> {r[:120]}")
    time.sleep(0.5)
    listed = bms(ctx, "list")
    res.note(f"/bms list -> {listed[:200]}")
    if (tracker_count(listed) or 0) < 1 or "golem" not in listed:
        res.fail(f"/bms list should show the golem tracker: {listed[:200]}")
    cleared = bms(ctx, "clear")
    res.note(f"/bms clear -> {cleared[:120]}")
    if not re.search(r"Closed [1-9]\d* tracker", cleared):
        res.fail(f"/bms clear should close at least 1 tracker: {cleared[:160]}")
    after = bms(ctx, "list")
    if tracker_count(after) != 0:
        res.fail(f"/bms list after /bms clear should report 0 trackers: {after[:160]}")
    bad = bms(ctx, "test no_such_model_xyz")
    if "Unknown model" not in bad:
        res.fail(f"/bms test with an unknown model should answer 'Unknown model': {bad[:160]}")
    time.sleep(5.5)  # the display of `test` removes itself after 100 ticks
    if a.displays() > 0:
        res.fail("the /bms test display is still there 6 s after the command")
    check_log(ctx, mark, res)


def case_bms_test(ctx, res):
    a = ctx.arena
    a.reset(target=False)
    mark = ctx.server.log.size()
    bms(ctx, "clear")
    t0 = time.time()
    r = bms(ctx, "test golem roar")
    res.note(f"/bms test golem roar -> {r[:140] or '(empty)'}")
    if "Showing" not in r:
        res.fail(f"/bms test golem roar did not report 'Showing': {r[:160]}")
    peak = 0
    while time.time() - t0 < 1.5:
        peak = max(peak, a.displays())
        time.sleep(0.1)
    if peak < 1:
        res.fail("the model of /bms test never appeared as a display")
    deadline = t0 + 5.5  # TEST_TICKS = 100 ticks = 5 s, plus a margin
    while a.displays() > 0 and time.time() < deadline:
        time.sleep(0.25)
    gone_at = time.time() - t0
    if a.displays() > 0:
        res.fail("the /bms test model is still there more than 100 ticks after the command")
    else:
        res.note(f"model gone {gone_at:.1f} s after the command (limit 100 ticks = 5 s)")
    check_log(ctx, mark, res)


def case_head_flame_once(ctx, res):
    """effect `bone` + follow: false: dropped where the head bone is at cast time, stays when the caster moves."""
    a = ctx.arena
    a.reset(target=False)
    mark = ctx.server.log.size()
    a.cast("bmf_golem_on")
    time.sleep(1.5)
    a.cast("bmf_head_flame_once")
    time.sleep(0.7)
    cx, cy, cz = CASTER_POS
    high = f"@e[type=item_display,x={f(cx - 4)},y={f(cy + 1.5)},z={f(cz - 4)},dx=8,dy=8,dz=8]"
    if a.count(high) < 1:
        res.fail("no display above the caster's feet right after the cast")
    ctx.server.cmd(f"tp {SEL_CASTER} {f(cx + 8)} {f(cy)} {f(cz)}")
    time.sleep(1.0)
    old = a.count(high)
    new = a.count(f"@e[type=item_display,x={f(cx + 4)},y={f(cy + 1.5)},z={f(cz - 4)},dx=8,dy=8,dz=8]")
    res.note(f"after teleport: {old} display(s) near the old spot, {new} near the new spot")
    if old < 1 or new != 0:
        res.fail(f"follow: false must keep the display where the head was (old={old}, new={new})")
    end = time.time() + 4  # duration 60 ticks = 3 s
    while a.displays() > 0 and time.time() < end:
        time.sleep(0.25)
    if a.displays() > 0:
        res.fail("display still present ~6 s after a `duration: 60` cast")
    check_log(ctx, mark, res)


CUSTOM = [
    ("startup: plugin enabled, no errors", "integration", lambda c, r: case_startup(c, r)),
    ("ms reload: no errors", "integration", lambda c, r: case_reload(c, r)),
    ("effect follow: default follows the caster", "integration", lambda c, r: case_follow(c, r, False)),
    ("effect follow: false pins the model", "integration", lambda c, r: case_follow(c, r, True)),
    ("effect duration: display removed on time", "integration", lambda c, r: case_duration_effect(c, r)),
    ("ModelSpell duration: model removed on time", "integration", lambda c, r: case_modelspell_duration(c, r)),
    ("ModelBuffSpell duration: model removed on expiry", "integration", lambda c, r: case_disguise_expiry(c, r)),
    ("conditions: hasbone / modelanimation", "integration", lambda c, r: case_conditions(c, r)),
    ("bmf_head_flame_once", "spells-features", lambda c, r: case_head_flame_once(c, r)),
    ("/bms version", "integration", lambda c, r: case_bms_version(c, r)),
    ("/bms list + clear", "integration", lambda c, r: case_bms_list_clear(c, r)),
    ("/bms test golem roar: removed within 100 ticks", "integration", lambda c, r: case_bms_test(c, r)),
]


# --------------------------------------------------------------------------- reports

def write_reports(results, total_time):
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    fails = sum(r.status == "FAIL" for r in results)
    skips = sum(r.status == "SKIP" for r in results)
    suite = ET.Element("testsuite", name="BetterModelsSpells integration", tests=str(len(results)),
                       failures=str(fails), skipped=str(skips), time=f"{total_time:.1f}")
    for r in results:
        tc = ET.SubElement(suite, "testcase", classname=r.group, name=r.name, time=f"{r.seconds:.1f}")
        if r.status == "FAIL":
            fe = ET.SubElement(tc, "failure", message="; ".join(r.problems)[:500] or "failed")
            fe.text = "\n".join(r.details)
        elif r.status == "SKIP":
            ET.SubElement(tc, "skipped", message="; ".join(r.details))
        out = ET.SubElement(tc, "system-out")
        out.text = "\n".join(r.details + [f"WARN {w}" for w in r.warnings])
    ET.ElementTree(suite).write(OUT_DIR / "junit.xml", encoding="utf-8", xml_declaration=True)
    (OUT_DIR / "report.json").write_text(json.dumps([
        dict(name=r.name, group=r.group, status=r.status, seconds=round(r.seconds, 1),
             problems=r.problems, details=r.details, warnings=r.warnings) for r in results], indent=2), encoding="utf-8")


def print_table(results):
    w = max(len(r.name) for r in results) + 2
    print()
    print(f"{'TEST'.ljust(w)}{'STATUS':8}{'TIME':>7}  NOTE")
    print("-" * (w + 40))
    for r in results:
        if r.status == "FAIL":
            note = r.problems[0][:110]
        elif r.status == "SKIP":
            note = r.details[0][:110] if r.details else ""
        else:
            note = f"{len(r.warnings)} warning(s)" if r.warnings else ""
        print(f"{r.name.ljust(w)}{r.status:8}{r.seconds:6.1f}s  {note}")
    c = {k: sum(r.status == k for r in results) for k in ("PASS", "FAIL", "SKIP")}
    print("-" * (w + 40))
    print(f"PASS {c['PASS']}   FAIL {c['FAIL']}   SKIP {c['SKIP']}   (reports: {OUT_DIR / 'junit.xml'}, {OUT_DIR / 'report.json'})")


# --------------------------------------------------------------------------- main

class Ctx:
    pass


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("tests", nargs="*", help="spell names (bm_fireball ...) or custom test name substrings; default: all")
    ap.add_argument("--no-launch", action="store_true", help="use the already running server (RCON %d / password '%s'); it is not stopped" % (RCON_PORT, RCON_PASSWORD))
    ap.add_argument("--keep-open", action="store_true", help="launch the server but leave it running afterwards (debugging)")
    ap.add_argument("--list", action="store_true")
    args = ap.parse_args()

    spells = discover_example_spells()
    plan = []  # (name, group, kind, payload)
    custom_names = {c[0] for c in CUSTOM}
    for sp in spells:
        if sp in custom_names:
            continue  # implemented as a custom case below
        if sp in SPECS:
            plan.append((sp, group_of(sp), "spec", SPECS[sp]))
        elif sp in SKIPS:
            plan.append((sp, group_of(sp), "skip", SKIPS[sp]))
        else:
            plan.append((sp, group_of(sp), "skip", "no integration test defined for this spell yet (add it to SPECS in run_tests.py)"))
    early = [c for c in CUSTOM if c[0].startswith(("startup", "ms reload"))]
    late = [c for c in CUSTOM if c not in early]
    plan = [(n, g, "custom", fn) for n, g, fn in early] + plan + [(n, g, "custom", fn) for n, g, fn in late]
    if args.list:
        for n, g, k, _ in plan:
            print(f"{n}  [{k}]")
        return 0
    if args.tests:
        wanted = [t.lower() for t in args.tests]
        plan = [p for p in plan if any(p[0].lower() == w or w in p[0].lower() for w in wanted)]
        if not plan:
            print("no test matches", args.tests)
            return 2
    # startup check always first when it is selected; spells skipped need no server work
    server = Server(launch=not args.no_launch)
    ctx = Ctx()
    ctx.server = server
    results = []
    t_start = time.time()
    try:
        server.start()
        server.wait_ready()
        ctx.arena = Arena(server)
        ctx.arena.build()
        for name, grp, kind, payload in plan:
            res = Result(name, grp)
            t0 = time.time()
            log(f"--- {name}")
            if kind == "skip":
                res.skip(payload)
            else:
                try:
                    if kind == "spec":
                        run_spec(ctx, name, payload, res)
                    else:
                        payload(ctx, res)
                except Exception as e:  # harness/RCON problem: not a plugin verdict
                    res.fail(f"harness error: {e!r}")
                    res.note(traceback.format_exc()[-800:])
            res.seconds = time.time() - t0
            log(f"    {res.status}")
            results.append(res)
    except Exception as e:
        log("fatal harness error:", repr(e))
        traceback.print_exc()
        r = Result("harness", "integration")
        r.fail(repr(e))
        results.append(r)
    finally:
        if not args.no_launch and not args.keep_open:
            log("stopping server (RCON stop) ...")
            server.stop()
        else:
            server.uninstall_test_yaml()
            # the test YAML stays loaded by the running server until its next reload.
    # after the stop: clean shutdown must not log errors either
    if not args.no_launch and not args.keep_open and server.proc is not None:
        entries = server.log.read(0)
        idx = next((k for k, e in enumerate(entries) if "Stopping server" in e), None)
        errors, _ = ServerLog.problems(entries[idx:] if idx is not None else [])
        r = Result("shutdown: clean stop, no errors", "integration")
        if idx is None:
            r.fail("no \"Stopping server\" line in the log")
        for e in errors:
            r.fail("shutdown log: " + e.strip().splitlines()[0][:200])
        results.append(r)
    if results:
        write_reports(results, time.time() - t_start)
        print_table(results)
    return 1 if any(r.status == "FAIL" for r in results) else 0


if __name__ == "__main__":
    sys.exit(main())
