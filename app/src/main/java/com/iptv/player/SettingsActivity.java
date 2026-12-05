package com.iptv.player;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {

    private EditText m3uEdit, epgEdit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        m3uEdit = findViewById(R.id.m3uEdit);
        epgEdit = findViewById(R.id.epgEdit);
        m3uEdit.setText(Store.m3u(this));
        epgEdit.setText(Store.epg(this));

        findViewById(R.id.saveBtn).setOnClickListener(v -> {
            String m = m3uEdit.getText().toString().trim();
            String e = epgEdit.getText().toString().trim();
            if (m.isEmpty()) {
                Toast.makeText(this, "M3U 地址不能为空", Toast.LENGTH_SHORT).show();
                return;
            }
            Store.save(this, m, e);
            // 清缓存，下次重新拉取
            Store.cache(this, "channels.m3u").delete();
            Store.cache(this, "epg.xml").delete();
            Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show();
            finish();
        });

        findViewById(R.id.resetBtn).setOnClickListener(v -> {
            m3uEdit.setText(Store.DEFAULT_M3U);
            epgEdit.setText(Store.DEFAULT_EPG);
        });

        findViewById(R.id.aboutBtn).setOnClickListener(v ->
                startActivity(new Intent(this, AboutActivity.class)));
    }
}
