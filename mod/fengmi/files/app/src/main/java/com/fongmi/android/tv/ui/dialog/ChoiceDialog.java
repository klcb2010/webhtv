package com.fongmi.android.tv.ui.dialog;
import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.widget.ListView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import com.fongmi.android.tv.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class ChoiceDialog {
 public interface OnChoice { void onSelected(int which); }
 public interface OnApply { void onApply(boolean[] checked); }
 public interface OnItemEnabled { boolean isEnabled(int which, boolean[] checked); }
 private ChoiceDialog() {}
 public static void showSingle(Fragment f,int title,CharSequence[] items,int selected,OnChoice cb){single(f.requireActivity(),title,items,selected,cb,true);}
 public static void showSingle(FragmentActivity a,int title,CharSequence[] items,int selected,OnChoice cb){single(a,title,items,selected,cb,true);}
 public static void showSingleNoCancel(Fragment f,int title,CharSequence[] items,int selected,OnChoice cb){single(f.requireActivity(),title,items,selected,cb,false);}
 public static void showSingleNoCancel(FragmentActivity a,int title,CharSequence[] items,int selected,OnChoice cb){single(a,title,items,selected,cb,false);}
 private static void single(FragmentActivity a,int title,CharSequence[] items,int selected,OnChoice cb,boolean cancel){
  MaterialAlertDialogBuilder b=new MaterialAlertDialogBuilder(a).setTitle(title).setSingleChoiceItems(items,selected,(d,w)->{if(cb!=null)cb.onSelected(w);d.dismiss();});
  if(cancel)b.setNegativeButton(R.string.dialog_negative,null); b.show();
 }
 public static void showMulti(Fragment f,int title,CharSequence[] items,boolean[] checked,OnApply cb){showMulti(f.getChildFragmentManager(),f.getString(title),items,checked,null,cb);}
 public static void showMulti(FragmentActivity a,int title,CharSequence[] items,boolean[] checked,OnApply cb){showMulti(a.getSupportFragmentManager(),a.getString(title),items,checked,null,cb);}
 public static void showMulti(FragmentManager manager,CharSequence title,CharSequence[] items,boolean[] checked,OnApply cb){showMulti(manager,title,items,checked,null,cb);}
 public static void showMulti(FragmentManager manager,CharSequence title,CharSequence[] items,boolean[] checked,OnItemEnabled itemEnabled,OnApply cb){
  MultiDialog dialog=new MultiDialog();dialog.title=title;dialog.items=items;dialog.checked=checked.clone();dialog.itemEnabled=itemEnabled;dialog.apply=cb;dialog.show(manager,"choice-multi");
 }
 public static final class MultiDialog extends DialogFragment {
  CharSequence title; CharSequence[] items; boolean[] checked; OnItemEnabled itemEnabled; OnApply apply;
  public MultiDialog() {}
  @NonNull @Override public Dialog onCreateDialog(Bundle state){
   boolean[] values=checked.clone();
   AlertDialog dialog=new MaterialAlertDialogBuilder(requireContext()).setTitle(title)
    .setMultiChoiceItems(items,values,(d,w,on)->{values[w]=on;updateEnabled((AlertDialog)d,values);})
    .setPositiveButton(R.string.dialog_positive,(d,w)->{if(apply!=null)apply.onApply(values);})
    .setNegativeButton(R.string.dialog_negative,null).create();
   dialog.setOnShowListener(d->updateEnabled(dialog,values));
   return dialog;
  }
  private void updateEnabled(AlertDialog dialog,boolean[] values){
   if(itemEnabled==null)return;
   ListView list=dialog.getListView();
   for(int i=0;i<values.length;i++){
    View child=list.getChildAt(i-list.getFirstVisiblePosition());
    if(child!=null)child.setEnabled(itemEnabled.isEnabled(i,values));
   }
  }
 }
}