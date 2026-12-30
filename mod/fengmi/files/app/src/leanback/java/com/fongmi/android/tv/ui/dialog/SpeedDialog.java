package com.fongmi.android.tv.ui.dialog;
import android.widget.LinearLayout;
import androidx.fragment.app.FragmentActivity;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.impl.SpeedListener;
import com.fongmi.android.tv.setting.FengmiPlayerSetting;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
public final class SpeedDialog {
 private SpeedDialog() {}
 public static void show(FragmentActivity a){
  Slider slider=new Slider(a);slider.setValueFrom(0.5f);slider.setValueTo(5f);slider.setStepSize(0.25f);slider.setValue(FengmiPlayerSetting.getSpeed());
  LinearLayout box=new LinearLayout(a);box.setPadding(24,12,24,4);box.addView(slider,new LinearLayout.LayoutParams(-1,-2));
  slider.addOnChangeListener((s,v,from)->((SpeedListener)a).setSpeed(v));
  new MaterialAlertDialogBuilder(a).setTitle(R.string.player_speed).setView(box).setNegativeButton(R.string.dialog_negative,null).show();
 }
}