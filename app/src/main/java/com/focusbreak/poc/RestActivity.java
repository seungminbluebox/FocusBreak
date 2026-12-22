package com.focusbreak.poc;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

// Launch directly from the notification to avoid a broadcast-to-activity trampoline.
public final class RestActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        sendBroadcast(new Intent(this, BreakActionReceiver.class).setAction("RESTED").putExtras(getIntent()));
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Toast.makeText(this, R.string.rest_feedback, Toast.LENGTH_SHORT).show();
        finish();
    }
}
