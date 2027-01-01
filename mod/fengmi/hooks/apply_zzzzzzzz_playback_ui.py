#!/usr/bin/env python3
"""fengmi: 播放界面打磨——
  1) 顶部只保留一行滚动标题（第二行只显示分辨率，不再重复标题）；
  2) 标题/分辨率/控制栏按钮加文字阴影，亮画面下也看得清；
  3) 去掉控制栏中间的空缺（layout_weight=1 的占位 View）；
  4) 播放器按钮清单补齐：指令(commands)、换源(change, 真换源)、解析(parse)。
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.playback-ui"
SHADOW = ('android:shadowColor="#CC000000"\n'
          '{indent}android:shadowDx="0"\n'
          '{indent}android:shadowDy="1"\n'
          '{indent}android:shadowRadius="3"\n')


def read(rel: str) -> Path:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[playback-ui] missing {rel}")
    return path


def once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[playback-ui] {label}: anchor count={count}")
    return text.replace(old, new, 1)


def edit(rel: str, old: str, new: str, label: str, mark: str | None = None) -> None:
    path = read(rel)
    text = path.read_text(encoding="utf-8")
    if mark and mark in text:
        print(f"[playback-ui] already patched {label}")
        return
    path.write_text(once(text, old, new, label), encoding="utf-8")
    print(f"[playback-ui] patched {label}")


def patch_styles() -> None:
    edit(
        "app/src/mobile/res/values/styles.xml",
        '    <style name="Control">\n'
        '        <item name="android:layout_width">wrap_content</item>\n'
        '        <item name="android:layout_height">wrap_content</item>\n'
        '        <item name="android:background">?attr/selectableItemBackgroundBorderless</item>\n'
        '        <item name="android:textColor">@color/yellow</item>\n'
        '        <item name="android:textSize">14sp</item>\n'
        '        <item name="android:padding">8dp</item>\n'
        '    </style>',
        '    <style name="Control">\n'
        '        <item name="android:layout_width">wrap_content</item>\n'
        '        <item name="android:layout_height">wrap_content</item>\n'
        '        <item name="android:background">?attr/selectableItemBackgroundBorderless</item>\n'
        '        <item name="android:textColor">@color/yellow</item>\n'
        '        <item name="android:textSize">14sp</item>\n'
        '        <item name="android:padding">8dp</item>\n'
        '        <item name="android:shadowColor">#CC000000</item>\n'
        '        <item name="android:shadowDx">0</item>\n'
        '        <item name="android:shadowDy">1</item>\n'
        '        <item name="android:shadowRadius">3</item>\n'
        '    </style>',
        "mobile Control style",
        "android:shadowColor",
    )
    edit(
        "app/src/leanback/res/values/styles.xml",
        '    <style name="Control">\n'
        '        <item name="android:layout_width">wrap_content</item>\n'
        '        <item name="android:layout_height">wrap_content</item>\n'
        '        <item name="android:background">@drawable/selector_chip</item>\n'
        '        <item name="android:focusable">true</item>\n'
        '        <item name="android:focusableInTouchMode">true</item>\n'
        '        <item name="android:nextFocusUp">@id/exo_progress</item>\n'
        '        <item name="android:textColor">@color/text</item>\n'
        '        <item name="android:textSize">14sp</item>\n'
        '    </style>',
        '    <style name="Control">\n'
        '        <item name="android:layout_width">wrap_content</item>\n'
        '        <item name="android:layout_height">wrap_content</item>\n'
        '        <item name="android:background">@drawable/selector_chip</item>\n'
        '        <item name="android:focusable">true</item>\n'
        '        <item name="android:focusableInTouchMode">true</item>\n'
        '        <item name="android:nextFocusUp">@id/exo_progress</item>\n'
        '        <item name="android:textColor">@color/text</item>\n'
        '        <item name="android:textSize">14sp</item>\n'
        '        <item name="android:shadowColor">#CC000000</item>\n'
        '        <item name="android:shadowDx">0</item>\n'
        '        <item name="android:shadowDy">1</item>\n'
        '        <item name="android:shadowRadius">3</item>\n'
        '    </style>',
        "leanback Control style",
        None,
    )


def patch_overlay_layouts() -> None:
    edit(
        "app/src/mobile/res/layout/view_control_vod.xml",
        '                android:id="@+id/title"\n'
        '                android:layout_width="wrap_content"\n'
        '                android:layout_height="wrap_content"\n'
        '                android:ellipsize="marquee"\n',
        '                android:id="@+id/title"\n'
        '                android:layout_width="wrap_content"\n'
        '                android:layout_height="wrap_content"\n'
        '                android:shadowColor="#CC000000"\n'
        '                android:shadowDx="0"\n'
        '                android:shadowDy="1"\n'
        '                android:shadowRadius="4"\n'
        '                android:ellipsize="marquee"\n',
        "mobile title shadow",
        "android:shadowDy=\"1\"\n                android:shadowRadius=\"4\"",
    )
    edit(
        "app/src/mobile/res/layout/view_control_vod.xml",
        '                android:id="@+id/subtitle"\n'
        '                android:layout_width="match_parent"\n'
        '                android:layout_height="wrap_content"\n',
        '                android:id="@+id/subtitle"\n'
        '                android:layout_width="match_parent"\n'
        '                android:layout_height="wrap_content"\n'
        '                android:shadowColor="#CC000000"\n'
        '                android:shadowDx="0"\n'
        '                android:shadowDy="1"\n'
        '                android:shadowRadius="4"\n',
        "mobile subtitle shadow",
    )
    for rel in ("app/src/leanback/res/layout/view_widget_vod.xml",):
        path = read(rel)
        text = path.read_text(encoding="utf-8")
        if "android:shadowDy=\"1\"" in text:
            print(f"[playback-ui] already patched {rel} shadow")
            continue
        for wid in ("title", "subtitle"):
            old = f'            android:id="@+id/{wid}"\n'
            new = (f'            android:id="@+id/{wid}"\n'
                   '            android:shadowColor="#CC000000"\n'
                   '            android:shadowDx="0"\n'
                   '            android:shadowDy="1"\n'
                   '            android:shadowRadius="4"\n')
            if text.count(old) == 1:
                text = text.replace(old, new, 1)
        path.write_text(text, encoding="utf-8")
        print(f"[playback-ui] patched {rel} shadows")


def patch_action_layouts() -> None:
    # 去掉控制栏中间的空缺（weight=1 占位 View）
    for rel in ("app/src/mobile/res/layout/view_control_vod_action.xml",):
        path = read(rel)
        text = path.read_text(encoding="utf-8")
        spacer = ('        <View\n'
                  '            android:layout_width="0dp"\n'
                  '            android:layout_height="0dp"\n'
                  '            android:layout_weight="1" />\n\n')
        if spacer in text:
            text = text.replace(spacer, "", 1)
            path.write_text(text, encoding="utf-8")
            print(f"[playback-ui] removed action spacer in {rel}")
    # 换源按钮 + 指令按钮 id
    for rel, anchor in (
        ("app/src/mobile/res/layout/view_control_vod_action.xml",
         '        <com.google.android.material.textview.MaterialTextView\n            android:id="@+id/parse"'),
        ("app/src/leanback/res/layout/view_control_vod_action.xml",
         '        <com.google.android.material.textview.MaterialTextView\n            android:id="@+id/parse"'),
    ):
        path = read(rel)
        text = path.read_text(encoding="utf-8")
        if 'android:id="@+id/change"' not in text and text.count(anchor) == 1:
            change = ('        <com.google.android.material.textview.MaterialTextView\n'
                      '            android:id="@+id/change"\n'
                      '            style="@style/Control"\n'
                      '            android:text="@string/play_change" />\n\n')
            text = text.replace(anchor, change + anchor, 1)
            print(f"[playback-ui] added change button in {rel}")
        buttons = '        <com.fongmi.android.tv.ui.custom.PlaybackButtonsView\n'
        if 'android:id="@+id/commands"' not in text and text.count(buttons) == 1:
            text = text.replace(buttons,
                                '        <com.fongmi.android.tv.ui.custom.PlaybackButtonsView\n'
                                '            android:id="@+id/commands"\n', 1)
            print(f"[playback-ui] added commands id in {rel}")
        path.write_text(text, encoding="utf-8")


def patch_button_setting() -> None:
    rel = "app/src/main/java/com/fongmi/android/tv/setting/PlayerButtonSetting.java"
    path = read(rel)
    text = path.read_text(encoding="utf-8")
    if "PARSE =" not in text:
        text = once(text,
                    '    public static final String DISC_MENU = "disc_menu";\n',
                    '    public static final String DISC_MENU = "disc_menu";\n'
                    '    public static final String PARSE = "parse";\n'
                    '    public static final String COMMANDS = "commands";\n',
                    "button ids")
    if "new Item(PARSE" not in text:
        text = once(text,
                    '            new Item(CHANGE, R.string.play_change),\n',
                    '            new Item(CHANGE, R.string.play_change),\n'
                    '            new Item(PARSE, R.string.parse),\n',
                    "parse item")
    if "new Item(COMMANDS" not in text:
        text = once(text,
                    '            new Item(DISC_MENU, R.string.play_disc_menu));\n',
                    '            new Item(DISC_MENU, R.string.play_disc_menu),\n'
                    '            new Item(COMMANDS, R.string.exo_command_buttons));\n',
                    "commands item")
    path.write_text(text, encoding="utf-8")


def patch_player_buttons_hook() -> None:
    for rel in ("app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
                "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"):
        path = read(rel)
        text = path.read_text(encoding="utf-8")
        if "PlayerButtonSetting.PARSE" not in text:
            text = once(text,
                        "        buttons.put(PlayerButtonSetting.CHANGE, mBinding.control.action.parse);\n",
                        "        buttons.put(PlayerButtonSetting.CHANGE, mBinding.control.action.change);\n"
                        "        buttons.put(PlayerButtonSetting.PARSE, mBinding.control.action.parse);\n"
                        "        buttons.put(PlayerButtonSetting.COMMANDS, mBinding.control.action.commands);\n",
                        rel + " button map")
        if "action.change.setOnClickListener" not in text:
            if "app/src/mobile" in rel:
                old = "        mBinding.control.action.parse.setOnClickListener(view -> onParse());\n"
                new = old + "        mBinding.control.action.change.setOnClickListener(view -> onChange()); // fengmi.playback-ui\n"
            else:
                old = "        mBinding.control.action.parse.setOnClickListener(view -> onParse());\n"
                new = old + "        mBinding.control.action.change.setOnClickListener(view -> onChange()); // fengmi.playback-ui\n"
            text = once(text, old, new, rel + " change listener")
        path.write_text(text, encoding="utf-8")
    # 解析按钮显示同时受「播放器按钮」清单控制
    for rel in ("app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
                "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"):
        path = read(rel)
        text = path.read_text(encoding="utf-8")
        old = "mBinding.control.action.parse.setVisibility(isUseParse() ? View.VISIBLE : View.GONE);"
        new = ("mBinding.control.action.parse.setVisibility(isUseParse() && "
               "com.fongmi.android.tv.setting.PlayerButtonSetting.isVisible(\"parse\") ? View.VISIBLE : View.GONE);")
        if old in text:
            text = text.replace(old, new)
            path.write_text(text, encoding="utf-8")
            print(f"[playback-ui] gated parse visibility in {rel}")
    # 指令按钮显隐受清单控制
    edit(
        "app/src/main/java/com/fongmi/android/tv/ui/custom/PlaybackButtonsView.java",
        "        boolean visible = engine == PlayerSetting.ENGINE_MPV || engine == PlayerSetting.ENGINE_EXO;\n",
        "        boolean visible = (engine == PlayerSetting.ENGINE_MPV || engine == PlayerSetting.ENGINE_EXO)\n"
        "                && com.fongmi.android.tv.setting.PlayerButtonSetting.isVisible(\"commands\"); // " + MARK + "\n",
        "PlaybackButtonsView visibility",
        MARK,
    )


def main() -> None:
    patch_styles()
    patch_overlay_layouts()
    patch_action_layouts()
    patch_button_setting()
    patch_player_buttons_hook()
    print("[playback-ui] done")


if __name__ == "__main__":
    main()
