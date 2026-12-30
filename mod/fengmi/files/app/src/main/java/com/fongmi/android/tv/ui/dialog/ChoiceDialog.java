package com.fongmi.android.tv.ui.dialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import com.fongmi.android.tv.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
public final class ChoiceDialog {
 public interface OnChoice { void onSelected(int which); }
 public interface OnApply { void onApply(boolean[] checked); }
 private ChoiceDialog() {}
 public static void showSingle(Fragment f,int title,CharSequence[] items,int selected,OnChoice cb){single(f.requireActivity(),title,items,selected,cb,true);}
 public static void showSingle(FragmentActivity a,int title,CharSequence[] items,int selected,OnChoice cb){single(a,title,items,selected,cb,true);}
 public static void showSingleNoCancel(Fragment f,int title,CharSequence[] items,int selected,OnChoice cb){single(f.requireActivity(),title,items,selected,cb,false);}
 public static void showSingleNoCancel(FragmentActivity a,int title,CharSequence[] items,int selected,OnChoice cb){single(a,title,items,selected,cb,false);}
 private static void single(FragmentActivity a,int title,CharSequence[] items,int selected,OnChoice cb,boolean cancel){
  MaterialAlertDialogBuilder b=new MaterialAlertDialogBuilder(a).setTitle(title).setSingleChoiceItems(items,selected,(d,w)->{if(cb!=null)cb.onSelected(w);d.dismiss();});
  if(cancel)b.setNegativeButton(R.string.dialog_negative,null); b.show();
 }
 public static void showMulti(Fragment f,int title,CharSequence[] items,boolean[] checked,OnApply cb){multi(f.requireActivity(),title,items,checked,cb);}
 public static void showMulti(FragmentActivity a,int title,CharSequence[] items,boolean[] checked,OnApply cb){multi(a,title,items,checked,cb);}
 private static void multi(FragmentActivity a,int title,CharSequence[] items,boolean[] checked,OnApply cb){
  boolean[] values=checked.clone();
  new MaterialAlertDialogBuilder(a).setTitle(title).setMultiChoiceItems(items,values,(d,w,on)->values[w]=on)
   .setPositiveButton(R.string.dialog_positive,(d,w)->{if(cb!=null)cb.onApply(values);})
   .setNegativeButton(R.string.dialog_negative,null).show();
 }
}