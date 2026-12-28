"""Generate the CC0 effect sounds for Nelum Home.

All tones are original, simple sine-based tones. No third-party audio is used.
Run from the project root: python tools/generate_sounds.py
"""
import math
import os
import struct
import wave

RATE = 44100
OUT = "app/src/main/res/raw"


def envelope(i, n, attack=0.01, release=0.08):
    t = i / RATE
    total = n / RATE
    a = min(1.0, t / attack) if attack > 0 else 1.0
    r = min(1.0, (total - t) / release) if release > 0 else 1.0
    return max(0.0, min(a, r))


def tone(freq, seconds, amp=0.5, attack=0.01, release=0.1, harmonics=False):
    n = int(RATE * seconds)
    out = []
    for i in range(n):
        t = i / RATE
        v = math.sin(2 * math.pi * freq * t)
        if harmonics:
            v += 0.25 * math.sin(2 * math.pi * freq * 2 * t)
            v += 0.12 * math.sin(2 * math.pi * freq * 3 * t)
        out.append(amp * v * envelope(i, n, attack, release))
    return out


def silence(seconds):
    return [0.0] * int(RATE * seconds)


def write(name, samples):
    os.makedirs(OUT, exist_ok=True)
    # Soft limiter so the loud warning stays clean.
    samples = [max(-1.0, min(1.0, s)) for s in samples]
    with wave.open(os.path.join(OUT, name), "w") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(s * 32767)) for s in samples))


# Tap: short soft click, under 0.2 seconds.
write("tap.wav", tone(780, 0.09, amp=0.22, attack=0.002, release=0.07))

# Charger plugged in: gentle rising chime.
write("charger_in.wav",
      tone(523.25, 0.22, 0.32) + tone(659.25, 0.22, 0.32) + tone(783.99, 0.36, 0.34, release=0.2))

# Charger removed: gentle falling tone.
write("charger_out.wav",
      tone(783.99, 0.2, 0.3) + tone(659.25, 0.2, 0.3) + tone(523.25, 0.34, 0.28, release=0.18))

# Unlock: soft welcome chime, under 1 second.
write("unlock.wav",
      tone(523.25, 0.2, 0.28) + tone(659.25, 0.2, 0.28) + tone(783.99, 0.28, 0.26, release=0.16))

# App notification: clear two-note bell.
write("notification.wav",
      tone(880.0, 0.24, 0.42, attack=0.005, release=0.16, harmonics=True) +
      tone(1174.66, 0.42, 0.42, attack=0.005, release=0.3, harmonics=True))

# Low battery: louder three-note warning.
write("low_battery.wav",
      tone(880.0, 0.3, 0.75, attack=0.005, release=0.1) +
      tone(698.46, 0.3, 0.75, attack=0.005, release=0.1) +
      tone(523.25, 0.55, 0.8, attack=0.005, release=0.3))
print("Generated CC0 effect sounds in", OUT)
