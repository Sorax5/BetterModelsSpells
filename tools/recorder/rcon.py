"""Minimal stdlib RCON client (Source RCON protocol, as used by Minecraft)."""
import socket
import struct


class RconError(Exception):
    pass


class Rcon:
    def __init__(self, host="127.0.0.1", port=25575, password="", timeout=10.0):
        self.host, self.port, self.password, self.timeout = host, port, password, timeout
        self.sock = None
        self._id = 0

    def connect(self):
        self.sock = socket.create_connection((self.host, self.port), timeout=self.timeout)
        rid = self._send(3, self.password)
        while True:
            got_id, _typ, _body = self._recv()
            if got_id == -1:
                raise RconError("RCON authentication failed")
            if got_id == rid:
                return self

    def close(self):
        if self.sock:
            try:
                self.sock.close()
            finally:
                self.sock = None

    def _send(self, ptype, body):
        self._id += 1
        data = struct.pack("<ii", self._id, ptype) + body.encode("utf-8") + b"\x00\x00"
        self.sock.sendall(struct.pack("<i", len(data)) + data)
        return self._id

    def _recvn(self, n):
        buf = b""
        while len(buf) < n:
            chunk = self.sock.recv(n - len(buf))
            if not chunk:
                raise RconError("connection closed")
            buf += chunk
        return buf

    def _recv(self):
        (length,) = struct.unpack("<i", self._recvn(4))
        data = self._recvn(length)
        rid, ptype = struct.unpack("<ii", data[:8])
        return rid, ptype, data[8:-2].decode("utf-8", "replace")

    def command(self, cmd):
        if cmd.startswith("/"):
            cmd = cmd[1:]
        rid = self._send(2, cmd)
        while True:
            got_id, _t, body = self._recv()
            if got_id == rid:
                return body
