package com.fongmi.android.tv.ui.dialog;
import android.widget.LinearLayout;
import androidx.fragment.app.Fragment;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.impl.SpeedListener;
import com.fongmi.android.tv.setting.FengmiPlayerSetting;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
public final class SpeedDialog {
 private SpeedDialog() {}
 public static void show(Fragment f){
  Slider slider=new Slider(f.requireContext());slider.setValueFrom(0.5f);slider.setValueTo(5f);slider.setStepSize(0.25f);slider.setValue(FengmiPlayerSetting.getSpeed());
  LinearLayout box=new LinearLayout(f.requireContext());box.setPadding(24,12,24,4);box.addView(slider,new LinearLayout.LayoutParams(-1,-2));
  new MaterialAlertDialogBuilder(f.requireContext()).setTitle(R.string.player_speed).setView(box)
   .setPositiveButton(R.string.dialog_positive,(d,w)->((SpeedListener)f).setSpeed(slider.getValue()))
   .setNegativeButton(R.string.dialog_negative,null).show();
 }
}