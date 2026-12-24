#!/usr/bin/env python3
"""Looks for texts on the emulator's screen (full regular expressions) and prints their center."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ABOVE_BUTTONS = 2270  # out of the 2400 pixels of a Pixel 7
DEADLINE = time.monotonic() + 45


def read() -> list[tuple[str, int, int]]:
    """The texts shown and their center."""
    command = ["adb", "exec-out", "uiautomator", "dump", "/dev/tty"]
    try:
        output = subprocess.run(command, capture_output=True, text=True, timeout=15).stdout
    except subprocess.TimeoutExpired:
        return []
    end = output.rfind("</hierarchy>")
    if end < 0:
        return []
    texts = []
    for node in ET.fromstring(output[output.index("<?xml") : end + len("</hierarchy>")].encode()).iter("node"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        x, y = (x1 + x2) // 2, (y1 + y2) // 2
        # Under Android's own buttons, we would tap Home instead.
        if y <= ABOVE_BUTTONS:
            # Amounts contain non-breaking spaces.
            texts += [(t.replace("\u00a0", " "), x, y) for t in (node.get("text"), node.get("content-desc")) if t]
    return texts


seen = []
while time.monotonic() < DEADLINE:
    seen = read() or seen
    points = [next(((x, y) for text, x, y in seen if re.fullmatch(wanted, text)), None) for wanted in sys.argv[1:]]
    if all(points):
        for x, y in points:
            print(x, y)
        sys.exit()
    time.sleep(0.5)
sys.exit(f"{sys.argv[1:]} not found on screen. Texts seen: {[text for text, _, _ in seen]}")
