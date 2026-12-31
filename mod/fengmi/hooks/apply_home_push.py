#!/usr/bin/env python3
"""Inject the mobile home push FAB preference and expose it in Fengmi Personal Settings."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.home-push"


def patch_personal_activity() -> None:
    path = ROOT / "app/src/main/java/com/fongmi/android/tv/ui/activity/PersonalSettingActivity.java"
    text = path.read_text(encoding="utf-8")
    if "binding.homePush.setOnClickListener" not in text:
        anchor = "        bind(binding.homeEnterLive, binding.homeEnterLiveText, PersonalSettings.HOME_ENTER_LIVE, false);"
        if text.count(anchor) != 1:
            raise SystemExit("[home-push] PersonalSettingActivity listener anchor mismatch")
        text = text.replace(anchor, anchor + """
        binding.homePush.setOnClickListener(v -> {
            Setting.putHomePush(!Setting.isHomePush());
            refreshState();
        });""", 1)
    if "binding.homePushText.setText" not in text:
        anchor = "        binding.cspWarmupText.setText(getCspWarmupText());"
        if text.count(anchor) != 1:
            raise SystemExit("[home-push] PersonalSettingActivity refresh anchor mismatch")
        text = text.replace(anchor, anchor + """
        binding.homePushText.setText(PersonalSettings.label(Setting.isHomePush()));""", 1)
    path.write_text(text, encoding="utf-8")



def patch_refresh_event() -> None:
    path = ROOT / "app/src/main/java/com/fongmi/android/tv/event/RefreshEvent.java"
    if not path.is_file():
        raise SystemExit("[home-push] missing RefreshEvent")
    text = path.read_text(encoding="utf-8")
    if "homePush()" not in text:
        anchor = """    public static void player() {
        EventBus.getDefault().post(new RefreshEvent(Type.PLAYER));
    }
"""
        if text.count(anchor) != 1:
            raise SystemExit("[home-push] RefreshEvent.player anchor mismatch")
        text = text.replace(anchor, anchor + """
    public static void homePush() {
        EventBus.getDefault().post(new RefreshEvent(Type.HOME_PUSH));
    }
""", 1)
    enum_start = text.find("public enum Type")
    enum_end = text.find(chr(10) + "    }", enum_start) if enum_start >= 0 else -1
    if enum_start < 0 or enum_end < 0:
        raise SystemExit("[home-push] RefreshEvent enum block missing")
    enum_block = text[enum_start:enum_end]
    if "HOME_PUSH" not in enum_block:
        old_enum = "HOME, CATEGORY, HISTORY, KEEP, SIZE, THEME, LIVE, DETAIL, PLAYER, SUBTITLE, DANMAKU"
        if old_enum not in enum_block:
            raise SystemExit("[home-push] RefreshEvent enum anchor mismatch")
        text = text.replace(old_enum, old_enum + ", HOME_PUSH", 1)
    path.write_text(text, encoding="utf-8")


def patch_vod_refresh_event() -> None:
    path = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/VodFragment.java"
    text = path.read_text(encoding="utf-8")
    if "case HOME_PUSH:" not in text:
        anchor = """            case CATEGORY:
                if (mAdapter.getItemCount() > 0) getFragment().onRefresh();
                break;
"""
        if text.count(anchor) != 1:
            raise SystemExit("[home-push] VodFragment CATEGORY event anchor mismatch")
        text = text.replace(anchor, anchor + """            case HOME_PUSH:
                if (mBinding != null && mBinding.pager != null) {
                    setFabVisible(mBinding.pager.getCurrentItem());
                }
                break;
""", 1)
        path.write_text(text, encoding="utf-8")


def patch_vod_fragment() -> None:
    path = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/VodFragment.java"
    if not path.is_file():
        raise SystemExit("[home-push] missing mobile VodFragment")
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[home-push] VodFragment already patched")
        return
    package = "package com.fongmi.android.tv.ui.fragment;\n"
    if "import com.fongmi.android.tv.setting.Setting;" not in text:
        if text.count(package) != 1:
            raise SystemExit("[home-push] VodFragment package anchor mismatch")
        text = text.replace(package, package + "\nimport com.fongmi.android.tv.setting.Setting;\n", 1)
    text = text.replace("mBinding.link.show();", "applyHomePushFab(true);")
    text = text.replace("mBinding.link.setVisibility(View.VISIBLE);", "applyHomePushFab(false);")
    if "applyHomePushFab(true)" not in text and "applyHomePushFab(false)" not in text:
        raise SystemExit("[home-push] no link FAB visibility sites found")
    method = """
    private void applyHomePushFab(boolean animate) {
        if (!Setting.isHomePush()) {
            mBinding.link.setVisibility(View.GONE);
            return;
        }
        if (animate) mBinding.link.show();
        else mBinding.link.setVisibility(View.VISIBLE);
    } // """ + MARK + """

    @Override
    public void onResume() {
        super.onResume();
        try {
            if (mBinding != null) setFabVisible(mBinding.pager.getCurrentItem());
        } catch (Throwable ignored) {
        }
    }

"""
    end = text.rfind("\n}")
    if end < 0:
        raise SystemExit("[home-push] VodFragment class end missing")
    text = text[:end] + "\n" + method + text[end:]
    path.write_text(text, encoding="utf-8")
    print("[home-push] mobile VodFragment wired")


def main() -> None:
    patch_personal_activity()
    patch_refresh_event()
    patch_vod_refresh_event()
    patch_vod_fragment()
    print("[home-push] injection complete")


if __name__ == "__main__":
    main()
