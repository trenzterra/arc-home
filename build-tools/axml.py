#!/usr/bin/env python3
"""Writes AndroidManifest.xml in Android's binary XML format, without aapt2.

The manifest is described in Python below. Attribute resource ids come from android.R.attr.
Usage: axml.py OUT_FILE
"""
import struct
import sys

ANDROID_NS = "http://schemas.android.com/apk/res/android"

# android.R.attr ids (from android.jar)
ATTR = {
    "theme": 0x01010000, "label": 0x01010001, "icon": 0x01010002, "name": 0x01010003,
    "exported": 0x01010010, "clearTaskOnLaunch": 0x01010015, "stateNotNeeded": 0x01010016,
    "launchMode": 0x0101001d, "screenOrientation": 0x0101001e, "configChanges": 0x0101001f,
    "minSdkVersion": 0x0101020c, "versionCode": 0x0101021b, "versionName": 0x0101021c,
    "windowSoftInputMode": 0x0101022b, "excludeFromRecents": 0x01010017, "permission": 0x01010006, "targetSdkVersion": 0x01010270,
    "allowBackup": 0x01010280, "hardwareAccelerated": 0x010102d3, "resizeableActivity": 0x010104f6,
}
THEME_MATERIAL_NO_ACTION_BAR = 0x0103022e  # android.R.style.Theme_Material_NoActionBar
CONFIG = 0x10 | 0x20 | 0x40 | 0x80 | 0x100 | 0x200 | 0x400 | 0x800 | 0x1000

# Value helpers: (type, data)
def s(v): return ("str", v)
def i(v): return ("int", v)
def b(v): return ("bool", v)
def ref(v): return ("ref", v)

PKG = "dev.arclauncher"
VERSION_CODE = int(sys.argv[2]) if len(sys.argv) > 2 else 1
VERSION_NAME = sys.argv[3] if len(sys.argv) > 3 else "0.1.0"

def activity(cls, extra=None, children=()):
    a = {"name": s(PKG + "." + cls), "screenOrientation": i(0), "configChanges": i(CONFIG),
         "exported": b(False), "resizeableActivity": b(True)}
    if extra: a.update(extra)
    return ("activity", a, list(children))

def intent_filter(actions, categories):
    kids = [("action", {"name": s(x)}, []) for x in actions]
    kids += [("category", {"name": s(x)}, []) for x in categories]
    return ("intent-filter", {}, kids)

MANIFEST = ("manifest",
    {"versionCode": i(VERSION_CODE), "versionName": s(VERSION_NAME), "package": ("plain", PKG)},
    [
        ("uses-sdk", {"minSdkVersion": i(26), "targetSdkVersion": i(33)}, []),
        ("uses-permission", {"name": s("android.permission.SYSTEM_ALERT_WINDOW")}, []),
        ("uses-permission", {"name": s("android.permission.FOREGROUND_SERVICE")}, []),
        ("uses-permission", {"name": s("android.permission.PACKAGE_USAGE_STATS")}, []),
        ("uses-permission", {"name": s("android.permission.WRITE_SETTINGS")}, []),
        ("queries", {}, [("package", {"name": s("com.syu.ms")}, []), ("intent", {}, [
            ("action", {"name": s("android.intent.action.MAIN")}, []),
            ("category", {"name": s("android.intent.category.LAUNCHER")}, []),
        ])]),
        ("application", {"label": s("Arc Home"), "theme": ref(THEME_MATERIAL_NO_ACTION_BAR),
                          "allowBackup": b(True), "hardwareAccelerated": b(True)}, [
            activity("HomeActivity", {"exported": b(True), "launchMode": i(2),
                                      "stateNotNeeded": b(True), "clearTaskOnLaunch": b(True),
                                      "windowSoftInputMode": i(0x30)},
                     [intent_filter(["android.intent.action.MAIN"],
                                    ["android.intent.category.HOME",
                                     "android.intent.category.DEFAULT",
                                     "android.intent.category.LAUNCHER"])]),
            activity("EditActivity", {"label": s("Customise home")}),
            activity("AllAppsActivity", {"label": s("All apps")}),
            activity("KnobSetupActivity", {"label": s("Knob setup")}),
            activity("SwipeBarActivity", {"label": s("Floating button")}),
            ("service", {"name": s(PKG + ".GestureBarService"), "exported": b(False)}, []),
            ("service", {"name": s(PKG + ".ArcAccessibility"), "label": s("Arc Home floating button"),
                         "exported": b(True), "permission": s("android.permission.BIND_ACCESSIBILITY_SERVICE")},
             [intent_filter(["android.accessibilityservice.AccessibilityService"], [])]),
        ]),
    ])

# ---------------------------------------------------------------- encoder
def collect(node, attrs_with_id, others):
    tag, attrs, kids = node
    others.add(tag)
    for k, (t, v) in attrs.items():
        if t == "plain":
            others.add(k)
        else:
            attrs_with_id.add(k)
        if t in ("str", "plain"):
            others.add(v)
    for k in kids:
        collect(k, attrs_with_id, others)

with_id, other = set(), set()
collect(MANIFEST, with_id, other)
id_names = sorted(with_id, key=lambda n: ATTR[n])
strings = list(id_names) + sorted(x for x in other | {"android", ANDROID_NS} if x not in with_id)
index = {v: n for n, v in enumerate(strings)}

def string_pool():
    offs, data = [], b""
    for st in strings:
        offs.append(len(data))
        enc = st.encode("utf-16-le")
        data += struct.pack("<H", len(st)) + enc + b"\0\0"
    while len(data) % 4: data += b"\0"
    hdr = 28
    start = hdr + 4 * len(strings)
    body = struct.pack("<IIIII", len(strings), 0, 0, start, 0) + b"".join(struct.pack("<I", o) for o in offs) + data
    return struct.pack("<HHI", 0x0001, hdr, 8 + len(body)) + body

def res_map():
    body = b"".join(struct.pack("<I", ATTR[n]) for n in id_names)
    return struct.pack("<HHI", 0x0180, 8, 8 + len(body)) + body

NONE = 0xFFFFFFFF
line = [1]

def node_hdr(t, size):
    line[0] += 1
    return struct.pack("<HHIII", t, 16, size, line[0], NONE)

def encode_attr(name, t, v):
    if t == "plain":
        ns, raw, vt, data = NONE, index[v], 0x03, index[v]
    else:
        ns = index[ANDROID_NS]
        if t == "str": raw, vt, data = index[v], 0x03, index[v]
        elif t == "int": raw, vt, data = NONE, 0x10, v
        elif t == "bool": raw, vt, data = NONE, 0x12, (0xFFFFFFFF if v else 0)
        elif t == "ref": raw, vt, data = NONE, 0x01, v
        else: raise ValueError(t)
    return struct.pack("<IIIHBBI", ns, index[name], raw, 8, 0, vt, data)

def element(node):
    tag, attrs, kids = node
    # Attributes with resource ids first, sorted by id (the framework relies on this order).
    items = sorted(attrs.items(), key=lambda kv: (kv[1][0] == "plain", ATTR.get(kv[0], 0)))
    ab = b"".join(encode_attr(k, t, v) for k, (t, v) in items)
    ext = struct.pack("<IIHHHHHH", NONE, index[tag], 20, 20, len(items), 0, 0, 0)
    out = node_hdr(0x0102, 16 + len(ext) + len(ab)) + ext + ab
    for k in kids:
        out += element(k)
    out += node_hdr(0x0103, 24) + struct.pack("<II", NONE, index[tag])
    return out

body = string_pool() + res_map()
body += node_hdr(0x0100, 24) + struct.pack("<II", index["android"], index[ANDROID_NS])
body += element(MANIFEST)
body += node_hdr(0x0101, 24) + struct.pack("<II", index["android"], index[ANDROID_NS])
out = struct.pack("<HHI", 0x0003, 8, 8 + len(body)) + body
open(sys.argv[1], "wb").write(out)
