package com.risecity.mobile;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;

/** Only launches an explicitly registered, same-APK runtime implementing the
 * Rise City contract. An authorized integration is installed at build time,
 * not downloaded as executable code. This preview contains no runtime. */
final class GameBridge {
    static final String ACTIVITY="com.risecity.runtime.GameActivity";
    static final String CONTRACT="com.risecity.runtime.api";
    static boolean independentAvailable(Activity owner) {
        try {
            ActivityInfo info=owner.getPackageManager().getActivityInfo(
                new ComponentName(owner.getPackageName(),ACTIVITY), PackageManager.GET_META_DATA);
            return info.enabled && !info.exported && owner.getPackageName().equals(info.packageName)
                && info.metaData!=null && info.metaData.getInt(CONTRACT,0)==1;
        }catch(Exception e){return false;}
    }
    static boolean start(Activity owner,String nickname) {
        if(!independentAvailable(owner)||nickname==null||!nickname.matches("[A-Za-z0-9]{2,}_[A-Za-z0-9]{2,}")||nickname.length()>24)return false;
        try {
            Intent i=new Intent().setComponent(new ComponentName(owner.getPackageName(),ACTIVITY));
            i.putExtra("host",Config.HOST);i.putExtra("port",Config.PORT);
            i.putExtra("nickname", nickname);
            i.putExtra("dataRoot",Config.gameDir(owner).getAbsolutePath());
            owner.startActivity(i);return true;
        }catch(Exception|LinkageError e){return false;}
    }
}
