package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Button button = new Button(this);
        button.setText("coming soon");
        button.setAllCaps(false);
        button.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setMessage("You’re still here? The app’s not ready. Go home. Go!")
                .setPositiveButton(android.R.string.ok, null)
                .show());

        FrameLayout screen = new FrameLayout(this);
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        screen.addView(button, position);
        setContentView(screen);
    }
}
