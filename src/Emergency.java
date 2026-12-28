package com.justawesome360.comingsoon;

import android.content.Context;
import android.content.Intent;

final class Emergency {
    static final String CHANGE = "change_length";

    private Emergency() {}

    static void request(Context context) {
        launch(context, false);
    }

    static void configure(Context context) {
        launch(context, true);
    }

    private static void launch(Context context, boolean change) {
        context.startActivity(new Intent(context, EmergencyActivity.class)
            .putExtra(CHANGE, change).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
