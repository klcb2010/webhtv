package com.fongmi.android.tv.ui.dialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.setting.FengmiPlayerSetting;
import com.fongmi.android.tv.utils.ResUtil;
import java.util.Arrays;
public final class PlayerKernelDialog {
 public interface Listener { void onSelected(int player); }
 private PlayerKernelDialog() {}
 public static void show(FragmentActivity a,int selected,Listener cb){int cur=FengmiPlayerSetting.sanitizePlayer(selected);String[] all=ResUtil.getStringArray(R.array.select_player_kernel);ChoiceDialog.showSingleNoCancel(a,R.string.player_kernel,Arrays.copyOf(all,FengmiPlayerSetting.getEngineCount()),cur,w->notifySelected(cur,w,cb));}
 public static void show(Fragment f,int selected,Listener cb){int cur=FengmiPlayerSetting.sanitizePlayer(selected);String[] all=ResUtil.getStringArray(R.array.select_player_kernel);ChoiceDialog.showSingleNoCancel(f,R.string.player_kernel,Arrays.copyOf(all,FengmiPlayerSetting.getEngineCount()),cur,w->notifySelected(cur,w,cb));}
 private static void notifySelected(int cur,int value,Listener cb){int target=FengmiPlayerSetting.sanitizePlayer(value);if(target!=cur&&cb!=null)cb.onSelected(target);}
}