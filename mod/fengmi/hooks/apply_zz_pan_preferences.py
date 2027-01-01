#!/usr/bin/env python3
"""Port MPV search-result priority and direct-pan priority to Fengmi 5.8.9."""
import sys
from pathlib import Path
ROOT=Path(sys.argv[1] if len(sys.argv)>1 else ".").resolve()
MARK="fengmi.pan-preferences"

def get(rel):
 p=ROOT/rel
 if not p.is_file(): raise SystemExit("[pan-preferences] missing "+rel)
 return p,p.read_text(encoding="utf-8")

def once(t,a,b,label):
 n=t.count(a)
 if n!=1: raise SystemExit("[pan-preferences] "+label+" anchor count="+str(n))
 return t.replace(a,b,1)

def patch_setting():
 p,t=get("app/src/main/java/com/fongmi/android/tv/setting/Setting.java")
 if "getSearchResultPrefer()" in t:return
 methods="""
    // fengmi.pan-preferences: 0速度 1网盘 2音乐 3短剧 4影视
    public static final int SEARCH_PREFER_SPEED=0, SEARCH_PREFER_PAN=1, SEARCH_PREFER_MUSIC=2, SEARCH_PREFER_SHORT=3, SEARCH_PREFER_VOD=4;
    public static int getSearchResultPrefer(){int v=Prefers.getInt("search_result_prefer",-1);if(v>=0&&v<=4)return v;return Prefers.getBoolean("search_pan_first",false)?SEARCH_PREFER_PAN:SEARCH_PREFER_SPEED;}
    public static void putSearchResultPrefer(int v){Prefers.put("search_result_prefer",v<0||v>4?SEARCH_PREFER_PAN:v);}
    public static boolean isSearchPreferActive(){return getSearchResultPrefer()!=SEARCH_PREFER_SPEED;}
    public static String getSearchResultPreferText(){switch(getSearchResultPrefer()){case SEARCH_PREFER_PAN:return "网盘";case SEARCH_PREFER_MUSIC:return "音乐";case SEARCH_PREFER_SHORT:return "短剧";case SEARCH_PREFER_VOD:return "影视";default:return "速度";}}
    public static boolean isPlayDirectPanPrefer(){return Prefers.getBoolean("play_direct_pan_prefer",false);}
    public static void putPlayDirectPanPrefer(boolean v){Prefers.put("play_direct_pan_prefer",v);}
"""
 i=t.rfind("}")
 if i<0:raise SystemExit("[pan-preferences] Setting class end missing")
 p.write_text(t[:i]+"\n"+methods+"\n"+t[i:],encoding="utf-8")

def row(tv,pan):
 ident="searchPanFirst" if pan else "playDirectPanPrefer"
 label="搜索结果排序优先" if pan else "直达播放网盘优先"
 bg="@drawable/selector_item" if tv else "@drawable/shape_item"
 size="18sp" if tv else "16sp"
 focus='            android:focusable="true"\n            android:focusableInTouchMode="true"\n' if tv else ""
 return f'''        <androidx.appcompat.widget.LinearLayoutCompat
            android:id="@+id/{ident}"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:background="{bg}"
{focus}            android:orientation="horizontal"
            android:padding="8dp">
            <com.google.android.material.textview.MaterialTextView
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:text="{label}"
                android:textColor="@color/white"
                android:textSize="{size}" />
            <com.google.android.material.textview.MaterialTextView
                android:id="@+id/{ident}Text"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:gravity="end"
                android:textColor="@color/white"
                android:textSize="{size}" />
        </androidx.appcompat.widget.LinearLayoutCompat>
'''

def patch_activity():
 p,t=get("app/src/main/java/com/fongmi/android/tv/ui/activity/PersonalSettingActivity.java")
 if MARK in t:return
 a="""        binding.homePush.setOnClickListener(v -> {
            Setting.putHomePush(!Setting.isHomePush());
            com.fongmi.android.tv.event.RefreshEvent.homePush();
            refreshState();
        });"""
 b=a+"""
        binding.searchPanFirst.setOnClickListener(v -> {
            Setting.putSearchResultPrefer((Setting.getSearchResultPrefer()+1)%5);
            refreshState();
        });
        binding.playDirectPanPrefer.setOnClickListener(v -> {
            Setting.putPlayDirectPanPrefer(!Setting.isPlayDirectPanPrefer());
            refreshState();
        });"""
 t=once(t,a,b,"PersonalSettingActivity listeners")
 a="        binding.homePushText.setText(PersonalSettings.label(Setting.isHomePush()));"
 b=a+"""
        binding.searchPanFirstText.setText(Setting.getSearchResultPreferText());
        binding.playDirectPanPreferText.setText(PersonalSettings.label(Setting.isPlayDirectPanPrefer()));"""
 t=once(t,a,b,"PersonalSettingActivity refresh")
 t=t.replace("public class PersonalSettingActivity extends BaseActivity {","public class PersonalSettingActivity extends BaseActivity { // "+MARK,1)
 p.write_text(t,encoding="utf-8")

def patch_layout(rel,tv):
 p,t=get(rel)
 if "@+id/searchPanFirst" in t:return
 a='        <androidx.appcompat.widget.LinearLayoutCompat\n            android:id="@+id/driveCheck"'
 t=once(t,a,row(tv,True)+"\n"+row(tv,False)+"\n"+a,rel)
 p.write_text(t,encoding="utf-8")

def patch_mobile_collect():
 rel="app/src/mobile/java/com/fongmi/android/tv/ui/fragment/CollectFragment.java"
 p,t=get(rel)
 if "sortPreferredSites(mSites)" not in t:
  health="        com.fongmi.android.tv.setting.SiteHealthStore.sortSites(mSites);"
  if health in t: t=once(t,health,health+"\n        com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredSites(mSites);","mobile setSites")
  else:
   a="mSites = VodConfig.get().getSites().stream().filter(Site::isSearchable).toList();"
   b="mSites = new java.util.ArrayList<>(VodConfig.get().getSites().stream().filter(Site::isSearchable).toList());\n        com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredSites(mSites);"
   t=once(t,a,b,"mobile setSites")
 if "mPanCollects" not in t:
  a="    private List<Site> mSites;\n"
  b=("    private List<Site> mSites;\n"
     "    private final java.util.List<Collect> mPanCollects = new java.util.ArrayList<>(); // "+MARK+"\n"
     "    private final java.util.List<Vod> mPanAllVods = new java.util.ArrayList<>();\n"
     "    private Collect mPanAllCollect;\n")
  t=once(t,a,b,"mobile collect fields")
 a="""    private void search() {
        if (mSites.isEmpty()) return;
        mCollectAdapter.setItems(List.of(Collect.all()), () -> mViewModel.searchContent(mSites, getKeyword(), false));
    }"""
 b="""    private void search() {
        if (mSites.isEmpty()) return;
        mPanCollects.clear();
        mPanAllVods.clear();
        mPanAllCollect = Collect.all();
        mCollectAdapter.setItems(List.of(mPanAllCollect), () -> mViewModel.searchContent(mSites, getKeyword(), false));
    }"""
 if "mPanAllCollect = Collect.all();" not in t: t=once(t,a,b,"mobile search")
 a="""    private void setCollect(Result result) {
        if (result == null || result.getList().isEmpty()) return;
        if (mCollectAdapter.getPosition() == 0) mSearchAdapter.addAll(result.getList());
        mCollectAdapter.add(Collect.create(result.getList()));
        mCollectAdapter.add(result.getList());
    }"""
 b="""    private void setCollect(Result result) {
        if (result == null || result.getList().isEmpty()) return;
        List<Vod> items = new java.util.ArrayList<>(result.getList());
        com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredVods(items);
        Collect incoming = Collect.create(items);
        Collect merged = null;
        for (Collect c : mPanCollects) if (c.equals(incoming)) { merged = c; break; }
        if (merged == null) mPanCollects.add(incoming);
        else merged.getList().addAll(items);
        mPanAllVods.addAll(items);
        boolean panMode = false;
        try {
            panMode = com.fongmi.android.tv.setting.Setting.getSearchResultPrefer() == com.fongmi.android.tv.setting.Setting.SEARCH_PREFER_PAN;
        } catch (Throwable ignored) {
        }
        List<Vod> allSorted;
        List<Collect> collectOrder;
        StringBuilder fengmiDbg = new StringBuilder();
        if (panMode) {
            List<Vod> panVods = new java.util.ArrayList<>();
            List<Vod> otherVods = new java.util.ArrayList<>();
            for (Vod v : mPanAllVods) {
                String sn = v.getSiteName() == null ? "" : v.getSiteName();
                boolean flag = false;
                try { flag = com.fongmi.android.tv.utils.PanSiteHelper.isPanVod(v); } catch (Throwable ignored) { }
                String vk = "";
                try { vk = v.getSite() == null ? "" : (v.getSite().getKey() + " " + v.getSite().getName()); } catch (Throwable ignored) { }
                boolean text = sn.contains("网盘") || sn.contains("云盘") || com.fongmi.android.tv.utils.PanSiteHelper.isPanText(sn + " " + vk);
                if (flag || text) panVods.add(v); else otherVods.add(v);
            }
            allSorted = new java.util.ArrayList<>(panVods);
            allSorted.addAll(otherVods);
            List<Collect> panCollects = new java.util.ArrayList<>();
            List<Collect> otherCollects = new java.util.ArrayList<>();
            for (Collect c : mPanCollects) {
                String nm = "";
                String ck = "";
                try { nm = c.getSite() == null ? "" : c.getSite().getName(); } catch (Throwable ignored) { }
                try { ck = c.getSite() == null ? "" : c.getSite().getKey(); } catch (Throwable ignored) { }
                String fv = "";
                try { fv = c.getList().isEmpty() ? "" : (c.getList().get(0).getSiteName() == null ? "" : c.getList().get(0).getSiteName()); } catch (Throwable ignored) { }
                boolean flag = false;
                try { flag = com.fongmi.android.tv.utils.PanSiteHelper.isPanCollect(c); } catch (Throwable ignored) { }
                boolean text = nm.contains("网盘") || nm.contains("云盘") || com.fongmi.android.tv.utils.PanSiteHelper.isPanText(nm + " " + ck + " " + fv);
                fengmiDbg.append(nm).append('/').append(ck).append('=').append(flag ? '1' : '0').append(text ? 't' : '-').append(' ');
                if (flag || text) panCollects.add(c); else otherCollects.add(c);
            }
            collectOrder = new java.util.ArrayList<>(panCollects);
            collectOrder.addAll(otherCollects);
        } else {
            allSorted = new java.util.ArrayList<>(com.fongmi.android.tv.utils.PanSiteHelper.sortPlaybackVods(mPanAllVods));
            collectOrder = com.fongmi.android.tv.utils.PanSiteHelper.orderPreferredCollects(mPanCollects);
        }
        if (mPanAllCollect == null) mPanAllCollect = Collect.all();
        mPanAllCollect.getList().clear();
        mPanAllCollect.getList().addAll(allSorted);
        List<Collect> display = new java.util.ArrayList<>();
        display.add(mPanAllCollect);
        display.addAll(collectOrder);
        try {
            com.fongmi.android.tv.utils.ModDebugLog.i("PanSort", "panMode=" + panMode + " allVods=" + allSorted.size() + " order=" + fengmiDbg);
        } catch (Throwable ignored) {
        }
        mCollectAdapter.setItems(display);
        if (mCollectAdapter.getPosition() == 0) {
            mSearchAdapter.setItems(new java.util.ArrayList<>(allSorted));
        }
    }
"""
 if "mPanAllVods.addAll(items);" not in t: t=once(t,a,b,"mobile setCollect")
 a="""    private void setSearch(Result result) {
        if (result == null) return;
        mScroller.endLoading(result);
        boolean same = !result.getList().isEmpty() && mCollectAdapter.getActivated().getSite().equals(result.getVod().getSite());
        if (same) mCollectAdapter.getActivated().getList().addAll(result.getList());
        if (same) mSearchAdapter.addAll(result.getList());
    }"""
 b="""    private void setSearch(Result result) {
        if (result == null) return;
        mScroller.endLoading(result);
        List<com.fongmi.android.tv.bean.Vod> items = new java.util.ArrayList<>(result.getList());
        com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredVods(items);
        boolean same = !items.isEmpty() && mCollectAdapter.getActivated().getSite().equals(result.getVod().getSite());
        if (same) {
            mCollectAdapter.getActivated().getList().addAll(items);
            com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredVods(mCollectAdapter.getActivated().getList());
        }
        if (same) mSearchAdapter.addAll(items);
    }"""
 if "sortPreferredVods(mCollectAdapter.getActivated().getList())" not in t: t=once(t,a,b,"mobile setSearch")
 p.write_text(t,encoding="utf-8")

def patch_tv_collect():
 rel="app/src/leanback/java/com/fongmi/android/tv/ui/activity/CollectActivity.java"
 p,t=get(rel)
 if "sortPreferredSites(mSites)" not in t:
  health="        com.fongmi.android.tv.setting.SiteHealthStore.sortSites(mSites);"
  if health in t: t=once(t,health,health+"\n        com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredSites(mSites);","TV setSites")
  else:
   a="mSites = VodConfig.get().getSites().stream().filter(Site::isSearchable).toList();"
   b="mSites = new java.util.ArrayList<>(VodConfig.get().getSites().stream().filter(Site::isSearchable).toList());\n        com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredSites(mSites);"
   t=once(t,a,b,"TV setSites")
 a="""        mViewModel.getSearch().observe(this, result -> {
            if (result.getList().isEmpty()) return;
            getFragment().addVideo(result.getList());
            mAdapter.add(Collect.create(result.getList()));
            mBinding.pager.getAdapter().notifyDataSetChanged();
        });"""
 b="""        mViewModel.getSearch().observe(this, result -> {
            if (result.getList().isEmpty()) return;
            List<com.fongmi.android.tv.bean.Vod> items = new java.util.ArrayList<>(result.getList());
            com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredVods(items);
            getFragment().addVideo(items);
            mAdapter.add(Collect.create(items));
            mBinding.pager.getAdapter().notifyDataSetChanged();
        });"""
 if "sortPreferredVods(items)" not in t:t=once(t,a,b,"TV search observer")
 p.write_text(t,encoding="utf-8")
 rel="app/src/leanback/java/com/fongmi/android/tv/ui/fragment/CollectFragment.java"
 p,t=get(rel)
 a="    public void addVideo(List<Vod> items) {\n        if (checkLastSize(items)"
 b="    public void addVideo(List<Vod> items) {\n        items = new java.util.ArrayList<>(items);\n        com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredVods(items);\n        if (checkLastSize(items)"
 if "sortPreferredVods(items)" not in t:t=once(t,a,b,"TV fragment addVideo")
 p.write_text(t,encoding="utf-8")
 rel="app/src/leanback/java/com/fongmi/android/tv/ui/adapter/CollectAdapter.java"
 p,t=get(rel)
 a="""    public void add(Collect item) {
        mItems.add(item);
        notifyItemInserted(mItems.size() - 1);
    }"""
 b="""    public void add(Collect item) {
        if (com.fongmi.android.tv.setting.Setting.isSearchPreferActive()
                && com.fongmi.android.tv.utils.PanSiteHelper.matchesSearchPreferCollect(item) && mItems.size() > 1) {
            mItems.add(1, item);
            notifyItemInserted(1);
            return;
        }
        mItems.add(item);
        notifyItemInserted(mItems.size() - 1);
    }"""
 if "matchesSearchPreferCollect(item)" not in t:t=once(t,a,b,"TV CollectAdapter")
 p.write_text(t,encoding="utf-8")

def patch_video(rel):
 p,t=get(rel)
 a="    public void renderSources(List<Vod> items) {"
 b=a+"\n        items = com.fongmi.android.tv.utils.PanSiteHelper.sortPlaybackVods(items);"
 if "sortPlaybackVods(items)" not in t:t=once(t,a,b,rel)
 p.write_text(t,encoding="utf-8")

def main():
 patch_setting();patch_activity()
 patch_layout("app/src/mobile/res/layout/activity_personal_setting.xml",False)
 patch_layout("app/src/leanback/res/layout/activity_personal_setting.xml",True)
 patch_mobile_collect();patch_tv_collect()
 patch_video("app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java")
 patch_video("app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java")
 print("[pan-preferences] injected")
if __name__=="__main__":main()
