package io.github.homelouis.carops;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;

/** While this app is being replaced, Android shows the unit's own home screen. This comes back afterwards. */
public class Updated extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) goHome(c);
    }

    static void goHome(Context c) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo now = c.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        if (now == null || !c.getPackageName().equals(now.activityInfo.packageName)) return; // The owner chose another home.
        // Without naming our class: Android takes an activity that is named for an ordinary app, and puts the map window behind those at every touch.
        try { c.startActivity(home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { Log.w("CarOps", "home", e); }
    }
}
