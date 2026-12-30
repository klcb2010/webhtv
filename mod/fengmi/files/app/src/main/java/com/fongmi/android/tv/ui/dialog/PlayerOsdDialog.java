package com.fongmi.android.tv.ui.dialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import com.fongmi.android.tv.R;
public final class PlayerOsdDialog {
 public interface Callback { void onApply(boolean[] checked); }
 private PlayerOsdDialog() {}
 public static void show(Fragment f,String[] items,boolean[] checked,Callback cb){ChoiceDialog.showMulti(f,R.string.player_osd,items,checked,cb::onApply);}
 public static void show(FragmentActivity a,String[] items,boolean[] checked,Callback cb){ChoiceDialog.showMulti(a,R.string.player_osd,items,checked,cb::onApply);}
}