#!/usr/bin/env python3
"""fengmi: 热门搜索三榜（电视/电影/综艺）+ 爱奇艺腾讯联想合并（mobile SearchFragment）。"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

XML = ROOT / "app/src/mobile/res/layout/fragment_search.xml"
FRAG = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SearchFragment.java"
MARK = "fengmi.search.hot"


def section(title: str, id_: str) -> str:
    return f'''
                <com.google.android.material.textview.MaterialTextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginStart="16dp"
                    android:layout_marginEnd="16dp"
                    android:layout_marginBottom="8dp"
                    android:text="{title}"
                    android:textColor="@color/white"
                    android:textSize="18sp" />

                <androidx.recyclerview.widget.RecyclerView
                    android:id="@+id/{id_}"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="-8dp"
                    android:clipChildren="false"
                    android:clipToPadding="false"
                    android:nestedScrollingEnabled="false"
                    android:overScrollMode="never"
                    android:paddingStart="8dp"
                    android:paddingEnd="8dp"
                    android:paddingBottom="8dp"
                    tools:itemCount="10"
                    tools:listitem="@layout/adapter_search_hot_word" />
'''


HOT_GROUP = ('''
            <!-- fengmi.search.hot -->
            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/hotGroup"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:clipChildren="false"
                android:clipToPadding="false"
                android:orientation="vertical"
                android:visibility="gone"
                tools:visibility="visible">
'''
    + section("电视榜", "hotTvRecycler")
    + section("电影榜", "hotMovieRecycler")
    + section("综艺榜", "hotVarietyRecycler")
    + '''
            </androidx.appcompat.widget.LinearLayoutCompat>
''')

XML_ANCHOR = '                tools:listitem="@layout/adapter_search_word" />\n'

IMPORT_ANCHOR = "import com.fongmi.android.tv.utils.Util;\n"
IMPORT_NEW = IMPORT_ANCHOR + ("import com.fongmi.android.tv.ui.adapter.HotWordAdapter; // " + MARK + "\n"
                              "import com.fongmi.android.tv.utils.SearchSuggest; // " + MARK + "\n"
                              "import com.github.catvod.utils.Prefers; // " + MARK + "\n")

FIELD_ANCHOR = "    private WordAdapter mWordAdapter;\n"
FIELD_NEW = FIELD_ANCHOR + f'''    // {MARK}
    private static final int HOT_LIMIT = 10;
    private HotWordAdapter mHotTvAdapter;
    private HotWordAdapter mHotMovieAdapter;
    private HotWordAdapter mHotVarietyAdapter;
    private java.util.List<Word.Data> mIqiyiWords = new java.util.ArrayList<>();
    private java.util.List<Word.Data> mTencentWords = new java.util.ArrayList<>();
    private int mSuggestSeq;
'''

SET_RECYCLER_ANCHOR = '''        mBinding.wordRecycler.setLayoutManager(new FlexboxLayoutManager(getContext(), FlexDirection.ROW));
'''
SET_RECYCLER_NEW = SET_RECYCLER_ANCHOR + f'''        // {MARK}
        setHotRecycler(mBinding.hotTvRecycler, mHotTvAdapter = new HotWordAdapter(this));
        setHotRecycler(mBinding.hotMovieRecycler, mHotMovieAdapter = new HotWordAdapter(this));
        setHotRecycler(mBinding.hotVarietyRecycler, mHotVarietyAdapter = new HotWordAdapter(this));
'''

HELPER_ANCHOR = "    @Override\n    protected void initEvent() {\n"
HELPER_NEW = f'''    // {MARK}
    private void setHotRecycler(androidx.recyclerview.widget.RecyclerView recyclerView, HotWordAdapter adapter) {{
        recyclerView.setHasFixedSize(false);
        recyclerView.setAdapter(adapter);
        recyclerView.setLayoutManager(new FlexboxLayoutManager(getContext(), FlexDirection.ROW));
    }}

''' + HELPER_ANCHOR

OLD_BLOCK = '''    private void getWord(String text) {
        if (text.isEmpty()) getHot();
        else getSuggest(text);
    }

    private void getHot() {
        mBinding.word.setText(R.string.search_hot);
        mWordAdapter.setItems(Word.objectFrom(Setting.getHot()).getData());
        OkHttp.newCall("https://api.web.360kan.com/v1/rank?cat=1", Map.of(HttpHeaders.REFERER, "https://www.360kan.com/rank/general")).enqueue(getCallback(true));
    }

    private void getSuggest(String text) {
        mBinding.word.setText(R.string.search_suggest);
        OkHttp.newCall("https://suggest.video.iqiyi.com/?if=mobile&key=" + Uri.encode(text)).enqueue(getCallback(false));
    }

    private Callback getCallback(boolean hot) {
        return new Callback() {
            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String result = response.body().string();
                if (TextUtils.isEmpty(result)) return;
                App.post(() -> setWordAdapter(result, hot));
            }
        };
    }

    private void setWordAdapter(String result, boolean save) {
        if (!save && mBinding.keyword.getText().toString().trim().isEmpty()) return;
        mWordAdapter.setItems(Word.objectFrom(result).getData());
        if (save) Setting.putHot(result);
    }
'''

NEW_BLOCK = f'''    private void getWord(String text) {{
        if (text.isEmpty()) getHot();
        else getSuggest(text);
    }}

    // {MARK} >>> start
    private void getHot() {{
        mSuggestSeq++;
        showHot(true);
        mHotTvAdapter.setItems(hotItems(Prefers.getString("fengmi_hot_tv", "")));
        mHotMovieAdapter.setItems(hotItems(Prefers.getString("fengmi_hot_movie", "")));
        mHotVarietyAdapter.setItems(hotItems(Prefers.getString("fengmi_hot_variety", "")));
        OkHttp.newCall(rankUrl(3), Map.of(HttpHeaders.REFERER, "https://www.360kan.com/rank/general")).enqueue(getHotCallback(mHotTvAdapter, "fengmi_hot_tv"));
        OkHttp.newCall(rankUrl(2), Map.of(HttpHeaders.REFERER, "https://www.360kan.com/rank/general")).enqueue(getHotCallback(mHotMovieAdapter, "fengmi_hot_movie"));
        OkHttp.newCall(rankUrl(4), Map.of(HttpHeaders.REFERER, "https://www.360kan.com/rank/general")).enqueue(getHotCallback(mHotVarietyAdapter, "fengmi_hot_variety"));
    }}

    private String rankUrl(int cat) {{
        return "https://api.web.360kan.com/v1/rank?cat=" + cat;
    }}

    private void showHot(boolean show) {{
        mBinding.word.setVisibility(show ? View.GONE : View.VISIBLE);
        mBinding.wordRecycler.setVisibility(show ? View.GONE : View.VISIBLE);
        mBinding.hotGroup.setVisibility(show ? View.VISIBLE : View.GONE);
    }}

    private java.util.List<Word.Data> hotItems(String result) {{
        java.util.List<Word.Data> data = Word.objectFrom(result).getData();
        return new java.util.ArrayList<>(data.subList(0, Math.min(data.size(), HOT_LIMIT)));
    }}

    private Callback getHotCallback(HotWordAdapter adapter, String key) {{
        return new Callback() {{
            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {{
                String result = response.body().string();
                if (TextUtils.isEmpty(result)) return;
                App.post(() -> setHotAdapter(adapter, key, result));
            }}
        }};
    }}

    private void setHotAdapter(HotWordAdapter adapter, String key, String result) {{
        if (!mBinding.keyword.getText().toString().trim().isEmpty()) return;
        Prefers.put(key, result);
        adapter.setItems(hotItems(result));
    }}

    private void getSuggest(String text) {{
        showHot(false);
        mBinding.word.setText(R.string.search_suggest);
        int seq = ++mSuggestSeq;
        mIqiyiWords = new java.util.ArrayList<>();
        mTencentWords = new java.util.ArrayList<>();
        OkHttp.newCall(SearchSuggest.iqiyiUrl(text)).enqueue(getSuggestCallback(seq, false));
        OkHttp.newCall(SearchSuggest.tencentUrl(text)).enqueue(getSuggestCallback(seq, true));
    }}

    private Callback getSuggestCallback(int seq, boolean tencent) {{
        return new Callback() {{
            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {{
                String result = response.body().string();
                if (TextUtils.isEmpty(result)) return;
                App.post(() -> setSuggestAdapter(seq, result, tencent));
            }}
        }};
    }}

    private void setSuggestAdapter(int seq, String result, boolean tencent) {{
        if (seq != mSuggestSeq || mBinding.keyword.getText().toString().trim().isEmpty()) return;
        if (tencent) mTencentWords = SearchSuggest.parseTencent(result);
        else mIqiyiWords = SearchSuggest.parseIqiyi(result);
        mWordAdapter.setItems(SearchSuggest.merge(mIqiyiWords, mTencentWords));
    }}
    // {MARK} <<< end
'''


def patch_xml() -> None:
    text = XML.read_text(encoding="utf-8")
    if MARK in text:
        print("[search-hot] xml already patched")
        return
    if text.count(XML_ANCHOR) != 1:
        raise SystemExit(f"[search-hot] ERROR: xml anchor count {text.count(XML_ANCHOR)}")
    XML.write_text(text.replace(XML_ANCHOR, XML_ANCHOR + HOT_GROUP, 1), encoding="utf-8")
    print("[search-hot] fragment_search.xml hotGroup added")


def patch_fragment() -> None:
    text = FRAG.read_text(encoding="utf-8")
    if MARK in text:
        print("[search-hot] SearchFragment already patched")
        return
    for anchor in (IMPORT_ANCHOR, FIELD_ANCHOR, SET_RECYCLER_ANCHOR, HELPER_ANCHOR, OLD_BLOCK):
        if text.count(anchor) != 1:
            raise SystemExit(f"[search-hot] ERROR: SearchFragment anchor count != 1 ({text.count(anchor)}): {anchor[:60]!r}")
    text = text.replace(IMPORT_ANCHOR, IMPORT_NEW, 1)
    text = text.replace(FIELD_ANCHOR, FIELD_NEW, 1)
    text = text.replace(SET_RECYCLER_ANCHOR, SET_RECYCLER_NEW, 1)
    text = text.replace(HELPER_ANCHOR, HELPER_NEW, 1)
    text = text.replace(OLD_BLOCK, NEW_BLOCK, 1)
    FRAG.write_text(text, encoding="utf-8")
    print("[search-hot] SearchFragment hot boards + merged suggest done")


def main() -> None:
    patch_xml()
    patch_fragment()


if __name__ == "__main__":
    main()
