#!/usr/bin/env python3
"""Fengmi libass: drop the libass stubs from the Media3 AARs and keep JNI classes.

FongMi/TV 5.8.9 talks to the private libass API (LibassConfiguration /
LibassPlaybackSession(configuration) / setBottomPositionFraction / ...). The
Media3 AARs built from Diaojiangjun/media only carry empty stubs for those
classes, while the AAR built from FongMi/media (libraries/exoplayer_libass,
old API) carries the real native pipeline (LibassMediaState, LibassSubtitleView,
LibassClockRenderer, LibassExtractorsFactory, LibassSubtitleParserFactory,
LibassNative, ...).

This hook removes the conflicting classes from the AARs; the replacements are
supplied as app sources under mod/fengmi/files/app/src/main/java/androidx/media3/.
"""
from __future__ import annotations

import io
import shutil
import sys
import zipfile
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
LIBS = ROOT / "app/libs"

# aar -> class entry prefixes removed from its classes.jar
STRIP = {
    "lib-exoplayer-release.aar": ("androidx/media3/exoplayer/libass/",),
    "lib-ui-release.aar": ("androidx/media3/ui/libass/",),
    # old-API session class, replaced by the 5.8.9 API implementation in app sources
    "lib-exoplayer-libass-release.aar": ("androidx/media3/exoplayer/libass/LibassPlaybackSession",),
}

KEEP_MARK = "# fengmi libass keep"
KEEP_RULES = """
# fengmi libass keep
-keep class androidx.media3.exoplayer.libass.** { *; }
-keep class androidx.media3.ui.libass.** { *; }
"""


def rewrite_jar(data: bytes, prefixes: tuple[str, ...]) -> tuple[bytes, int]:
    zin = zipfile.ZipFile(io.BytesIO(data))
    out = io.BytesIO()
    removed = 0
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as zout:
        for item in zin.infolist():
            name = item.filename
            if any(name.startswith(p) for p in prefixes):
                removed += 1
                continue
            zout.writestr(item, zin.read(name))
    return out.getvalue(), removed


def rewrite_aar(aar: Path, prefixes: tuple[str, ...]) -> int:
    tmp = aar.with_suffix(aar.suffix + ".tmp")
    removed = 0
    with zipfile.ZipFile(aar) as zin, zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as zout:
        for item in zin.infolist():
            data = zin.read(item.filename)
            if item.filename == "classes.jar":
                data, n = rewrite_jar(data, prefixes)
                removed += n
            zout.writestr(item, data)
    shutil.move(str(tmp), str(aar))
    return removed


def append_keep_rules() -> None:
    proguard = ROOT / "app/proguard-rules.pro"
    text = proguard.read_text(encoding="utf-8") if proguard.is_file() else ""
    if KEEP_MARK in text:
        print("[fengmi] libass keep rules already present")
        return
    if text and not text.endswith("\n"):
        text += "\n"
    proguard.write_text(text + KEEP_RULES, encoding="utf-8")
    print("[fengmi] appended libass keep rules to app/proguard-rules.pro")


def main() -> None:
    libass_aar = LIBS / "lib-exoplayer-libass-release.aar"
    if not libass_aar.is_file():
        raise SystemExit(f"[fengmi] FATAL: missing {libass_aar}; libass AAR was not built")

    with zipfile.ZipFile(libass_aar) as z:
        names = z.namelist()
    so = [n for n in names if n.endswith(".so")]
    print("[fengmi] libass AAR native entries:", so)
    for abi in ("arm64-v8a", "armeabi-v7a"):
        if not any(f"/{abi}/" in n for n in so):
            raise SystemExit(f"[fengmi] FATAL: libass AAR has no {abi} native library")

    for aar_name, prefixes in STRIP.items():
        aar = LIBS / aar_name
        if not aar.is_file():
            raise SystemExit(f"[fengmi] FATAL: missing {aar}")
        removed = rewrite_aar(aar, prefixes)
        print(f"[fengmi] {aar_name}: removed {removed} stub classes ({prefixes[0]})")
        if removed == 0:
            # FongMi/media 的 AAR 本身不含 stub（只有 Diaojiangjun/media 才带），属正常
            print(f"[fengmi] {aar_name}: no stub classes present, nothing to strip")

    append_keep_rules()
    print("[fengmi] libass hook done")


if __name__ == "__main__":
    main()
