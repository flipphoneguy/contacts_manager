package com.flipphoneguy.contactfix;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

public class SettingsActivity extends Activity {

    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        prefs = getSharedPreferences("contactfix", MODE_PRIVATE);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        buildCountryCodeSection();
        buildDedupSection();
    }

    // =========================================================================
    // Country code section
    // =========================================================================

    private void buildCountryCodeSection() {
        RadioGroup group = findViewById(R.id.radio_group_cc);
        int saved = prefs.getInt("country_code", CountryCodeHelper.CC_NONE);

        for (int i = 0; i < CountryCodeHelper.CC_LABELS.length; i++) {
            RadioButton rb = makeRadio(CountryCodeHelper.CC_LABELS[i], i);
            if (i == saved) rb.setChecked(true);
            group.addView(rb);
        }

        group.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(RadioGroup g, int checkedId) {
                View v = g.findViewById(checkedId);
                if (v != null && v.getTag() instanceof Integer) {
                    prefs.edit().putInt("country_code", (Integer) v.getTag()).apply();
                }
            }
        });
    }

    // =========================================================================
    // Dedup strictness section
    // =========================================================================

    private static final String[] DEDUP_LABELS = {
        "Exact match  —  name + phones + emails + org must all match",
        "Same phone  —  any shared phone number = duplicate",
        "Same name  —  same display name = duplicate  (aggressive)",
    };

    private void buildDedupSection() {
        RadioGroup group = findViewById(R.id.radio_group_dedup);
        int saved = prefs.getInt("dedup_strictness", StandardContact.STRICT_EXACT);

        for (int i = 0; i < DEDUP_LABELS.length; i++) {
            RadioButton rb = makeRadio(DEDUP_LABELS[i], i);
            if (i == saved) rb.setChecked(true);
            group.addView(rb);
        }

        group.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(RadioGroup g, int checkedId) {
                View v = g.findViewById(checkedId);
                if (v != null && v.getTag() instanceof Integer) {
                    prefs.edit().putInt("dedup_strictness", (Integer) v.getTag()).apply();
                }
            }
        });
    }

    // =========================================================================

    private RadioButton makeRadio(String label, int tag) {
        RadioButton rb = new RadioButton(this);
        rb.setText(label);
        rb.setId(View.generateViewId());
        rb.setTag(tag);
        rb.setTextSize(14f);
        int pad = dp(10);
        rb.setPadding(dp(8), pad, dp(8), pad);
        rb.setFocusable(true);
        return rb;
    }

    private int dp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
