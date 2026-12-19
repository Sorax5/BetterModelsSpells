"""Minimal headless Minecraft Java client (protocol 777 = MC 26.3, offline mode).

It only exists so the server has a *viewer* in the arena: BetterModel starts ticking a model (and so ends its
animations, which removes the model) only once a player is tracking it. The bot never moves: the test runner
teleports it with RCON. Packet ids come from the vanilla data generator (`--reports` -> packets.json).
Stdlib only.
"""
import hashlib
import socket
import struct
import threading
import uuid
import zlib

PROTOCOL = 777

# login
L_HELLO_C2S, L_ACK_C2S = 0, 3
L_DISCONNECT, L_COMPRESSION, L_FINISHED = 0, 3, 2
# configuration
C_DISCONNECT, C_FINISH, C_KEEPALIVE, C_PING, C_PACK_PUSH, C_KNOWN_PACKS = 2, 3, 4, 5, 9, 15
C_INFO_C2S, C_FINISH_C2S, C_KEEPALIVE_C2S, C_PONG_C2S, C_PACK_C2S, C_KNOWN_PACKS_C2S = 0, 3, 4, 5, 6, 7
# play
P_DISCONNECT, P_KEEPALIVE, P_PING, P_POSITION, P_PACK_PUSH, P_CHUNK_BATCH_END, P_START_CONFIG = 32, 45, 62, 73, 82, 11, 120
P_TELEPORT_C2S, P_KEEPALIVE_C2S, P_PONG_C2S, P_PACK_C2S, P_LOADED_C2S, P_CHUNK_BATCH_C2S = 0, 28, 45, 50, 44, 11


def varint(n):
    out = b""
    n &= 0xFFFFFFFF
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out += bytes([b | 0x80])
        else:
            return out + bytes([b])


def string(s):
    raw = s.encode("utf-8")
    return varint(len(raw)) + raw


class Bot:
    def __init__(self, name="ITBot", host="127.0.0.1", port=25565):
        self.name, self.host, self.port = name, host, port
        self.sock = None
        self.state = "login"
        self.threshold = -1
        self.in_play = threading.Event()
        self.closed = threading.Event()
        self.error = None
        self.thread = None

    # --- framing
    def _recvn(self, n):
        buf = b""
        while len(buf) < n:
            chunk = self.sock.recv(n - len(buf))
            if not chunk:
                raise ConnectionError("connection closed")
            buf += chunk
        return buf

    def _read_varint(self):
        n = shift = 0
        while True:
            b = self._recvn(1)[0]
            n |= (b & 0x7F) << shift
            if not b & 0x80:
                return n
            shift += 7

    @staticmethod
    def _varint_at(data, pos):
        n = shift = 0
        while True:
            b = data[pos]
            pos += 1
            n |= (b & 0x7F) << shift
            if not b & 0x80:
                return n, pos
            shift += 7

    def _send(self, pid, payload=b""):
        body = varint(pid) + payload
        if self.threshold >= 0:
            if len(body) >= self.threshold:
                body = varint(len(body)) + zlib.compress(body)
            else:
                body = varint(0) + body
        self.sock.sendall(varint(len(body)) + body)

    def _recv(self):
        length = self._read_varint()
        data = self._recvn(length)
        if self.threshold >= 0:
            size, pos = self._varint_at(data, 0)
            data = zlib.decompress(data[pos:]) if size else data[pos:]
        pid, pos = self._varint_at(data, 0)
        return pid, data[pos:]

    # --- lifecycle
    def start(self, timeout=60):
        self.thread = threading.Thread(target=self._run, daemon=True)
        self.thread.start()
        if not self.in_play.wait(timeout):
            raise RuntimeError(f"bot never reached the play state: {self.error!r}")

    def stop(self):
        try:
            if self.sock:
                self.sock.close()
        except OSError:
            pass

    def _run(self):
        try:
            self.sock = socket.create_connection((self.host, self.port), timeout=30)
            self.sock.settimeout(60)
            hs = varint(PROTOCOL) + string(self.host) + struct.pack(">H", self.port) + varint(2)
            self._send(0, hs)
            uid = uuid.UUID(bytes=hashlib.md5(("OfflinePlayer:" + self.name).encode()).digest()[:16])
            self._send(L_HELLO_C2S, string(self.name) + uid.bytes)
            while not self.closed.is_set():
                pid, data = self._recv()
                getattr(self, "_on_" + self.state)(pid, data)
        except Exception as e:  # noqa: BLE001 - connection ended
            self.error = e
        finally:
            self.closed.set()

    # --- states
    def _on_login(self, pid, data):
        if pid == L_COMPRESSION:
            self.threshold, _ = self._varint_at(data, 0)
        elif pid == L_FINISHED:
            self._send(L_ACK_C2S)
            self.state = "config"
            # client information: locale, view distance, chat mode, colors, skin parts, main hand,
            # text filtering, allow listing, particles
            self._send(C_INFO_C2S, string("en_us") + bytes([8]) + varint(0) + b"\x01" + bytes([0x7F])
                       + varint(1) + b"\x00" + b"\x01" + varint(2))
        elif pid == L_DISCONNECT:
            raise ConnectionError("login disconnect: " + data.decode("utf-8", "replace"))
        else:
            raise ConnectionError(f"unsupported login packet {pid} (online-mode server?)")

    def _on_config(self, pid, data):
        if pid == C_KNOWN_PACKS:
            self._send(C_KNOWN_PACKS_C2S, varint(0))
        elif pid == C_KEEPALIVE:
            self._send(C_KEEPALIVE_C2S, data[:8])
        elif pid == C_PING:
            self._send(C_PONG_C2S, data[:4])
        elif pid == C_PACK_PUSH:
            self._send(C_PACK_C2S, data[:16] + varint(3))  # accepted
            self._send(C_PACK_C2S, data[:16] + varint(0))  # successfully loaded
        elif pid == C_FINISH:
            self._send(C_FINISH_C2S)
            self.state = "play"
            self.in_play.set()
        elif pid == C_DISCONNECT:
            raise ConnectionError("config disconnect: " + data.decode("utf-8", "replace"))

    def _on_play(self, pid, data):
        if pid == P_KEEPALIVE:
            self._send(P_KEEPALIVE_C2S, data[:8])
        elif pid == P_PING:
            self._send(P_PONG_C2S, data[:4])
        elif pid == P_POSITION:
            # clientbound: varint id, position (3 doubles), delta (3 doubles), yRot, xRot (floats), relative flags;
            # serverbound accept_teleportation (since 26.3): varint id, x, y, z (doubles), yRot, xRot (floats).
            tid, pos = self._varint_at(data, 0)
            x, y, z = struct.unpack(">ddd", data[pos:pos + 24])
            yaw, pitch = struct.unpack(">ff", data[pos + 48:pos + 56])
            self._send(P_TELEPORT_C2S, varint(tid) + struct.pack(">dddff", x, y, z, yaw, pitch))
            self._send(P_LOADED_C2S)
        elif pid == P_CHUNK_BATCH_END:
            self._send(P_CHUNK_BATCH_C2S, struct.pack(">f", 9.0))
        elif pid == P_PACK_PUSH:
            self._send(P_PACK_C2S, data[:16] + varint(3))
            self._send(P_PACK_C2S, data[:16] + varint(0))
        elif pid == P_DISCONNECT:
            raise ConnectionError("play disconnect")
        elif pid == P_START_CONFIG:
            raise ConnectionError("server sent the bot back to configuration (unsupported)")
