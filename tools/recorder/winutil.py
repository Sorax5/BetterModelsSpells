"""Win32 helpers (ctypes): find the Minecraft window, park it off-screen, borderless, post keys to it.

Nothing here steals the user's focus or sends real input: keys go to the window with PostMessage.
"""
import ctypes
import ctypes.wintypes as wt
import time

user32 = ctypes.windll.user32
try:
    ctypes.windll.shcore.SetProcessDpiAwareness(2)
except Exception:
    pass

# Without argtypes ctypes truncates handles / mishandles negative values and SetWindowPos silently fails.
user32.SetWindowPos.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_int, ctypes.c_int, ctypes.c_int,
                                ctypes.c_int, ctypes.c_uint]
user32.SetWindowPos.restype = wt.BOOL
user32.ShowWindow.argtypes = [ctypes.c_void_p, ctypes.c_int]
user32.GetWindowTextLengthW.argtypes = [ctypes.c_void_p]
user32.GetWindowTextW.argtypes = [ctypes.c_void_p, wt.LPWSTR, ctypes.c_int]
user32.IsWindowVisible.argtypes = [ctypes.c_void_p]
user32.GetClientRect.argtypes = [ctypes.c_void_p, ctypes.POINTER(wt.RECT)]
user32.GetWindowRect.argtypes = [ctypes.c_void_p, ctypes.POINTER(wt.RECT)]
user32.ClientToScreen.argtypes = [ctypes.c_void_p, ctypes.POINTER(wt.POINT)]
user32.PostMessageW.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_size_t, ctypes.c_ssize_t]
user32.SetWindowLongPtrW.argtypes = [ctypes.c_void_p, ctypes.c_int, ctypes.c_ssize_t]
user32.SetWindowLongPtrW.restype = ctypes.c_ssize_t
user32.GetWindowLongPtrW.argtypes = [ctypes.c_void_p, ctypes.c_int]
user32.GetWindowLongPtrW.restype = ctypes.c_ssize_t
user32.MapVirtualKeyW.argtypes = [ctypes.c_uint, ctypes.c_uint]

HWND_NOTOPMOST = -2
SWP_NOSIZE, SWP_NOMOVE, SWP_NOACTIVATE, SWP_FRAMECHANGED = 0x1, 0x2, 0x10, 0x20
GWL_STYLE = -16
WS_POPUP, WS_VISIBLE = 0x80000000, 0x10000000
WM_KEYDOWN, WM_KEYUP = 0x100, 0x101
VK = {"F1": 0x70, "F3": 0x72, "F5": 0x74, "ESC": 0x1B, "ENTER": 0x0D}
OFFSCREEN_X = -12000  # far outside any monitor; WGC still receives frames


def _title(hwnd):
    n = user32.GetWindowTextLengthW(hwnd)
    buf = ctypes.create_unicode_buffer(n + 1)
    user32.GetWindowTextW(hwnd, buf, n + 1)
    return buf.value


EnumProc = ctypes.WINFUNCTYPE(ctypes.c_bool, ctypes.c_void_p, ctypes.c_void_p)


def find_window(prefix="Minecraft"):
    """Return (hwnd, title) of the visible top-level window whose title starts with prefix."""
    found = []

    def cb(hwnd, _):
        if user32.IsWindowVisible(hwnd):
            t = _title(hwnd)
            if t.startswith(prefix):
                found.append((hwnd, t))
        return True

    user32.EnumWindows(EnumProc(cb), 0)
    return found[0] if found else (None, None)


def park(hwnd, w=None, h=None):
    """Remove the frame, make it a plain client-sized window and move it off every monitor (no activation)."""
    style = user32.GetWindowLongPtrW(hwnd, GWL_STYLE)
    user32.SetWindowLongPtrW(hwnd, GWL_STYLE, (style & ~0x00CF0000 & ~0x00040000) | WS_POPUP | WS_VISIBLE)
    flags = SWP_NOACTIVATE | SWP_FRAMECHANGED | (0 if w else SWP_NOSIZE)
    user32.SetWindowPos(hwnd, HWND_NOTOPMOST, OFFSCREEN_X, 0, w or 0, h or 0, flags)


def client_rect(hwnd):
    """Client area in screen coordinates: (x, y, w, h)."""
    rc = wt.RECT()
    user32.GetClientRect(hwnd, ctypes.byref(rc))
    pt = wt.POINT(0, 0)
    user32.ClientToScreen(hwnd, ctypes.byref(pt))
    return pt.x, pt.y, rc.right - rc.left, rc.bottom - rc.top


def press(hwnd, name, hold=0.08):
    """Deliver a key press to the window without focus (PostMessage); GLFW reads it from its wndproc."""
    vk = VK[name.upper()]
    scan = user32.MapVirtualKeyW(vk, 0)
    down = 1 | (scan << 16)
    up = 1 | (scan << 16) | (1 << 30) | (1 << 31)
    user32.PostMessageW(hwnd, WM_KEYDOWN, vk, down)
    time.sleep(hold)
    user32.PostMessageW(hwnd, WM_KEYUP, vk, up)
    time.sleep(0.1)


user32.SendMessageW.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_size_t, ctypes.c_ssize_t]


def fake_focus(hwnd):
    """Tell the window it is active/focused (WM_ACTIVATE + WM_SETFOCUS) WITHOUT touching the real focus:
    Minecraft/GLFW then accepts the posted key events. The user's foreground window is unchanged."""
    user32.SendMessageW(hwnd, 0x0006, 1, 0)
    user32.SendMessageW(hwnd, 0x0007, 0, 0)
    time.sleep(0.2)
