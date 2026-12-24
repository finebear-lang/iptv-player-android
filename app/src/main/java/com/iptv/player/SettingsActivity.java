package com.iptv.player;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {

    private EditText m3uEdit, epgEdit, grokEdit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        m3uEdit = findViewById(R.id.m3uEdit);
        epgEdit = findViewById(R.id.epgEdit);
        grokEdit = findViewById(R.id.grokEdit);
        m3uEdit.setText(Store.m3u(this));
        epgEdit.setText(Store.epg(this));
        grokEdit.setText(Store.grokKey(this));

        findViewById(R.id.saveBtn).setOnClickListener(v -> {
            String m = m3uEdit.getText().toString().trim();
            String e = epgEdit.getText().toString().trim();
            String k = grokEdit.getText().toString().trim();
            // 开源版没有内置订阅，允许清空后由主界面提示去设置；内置订阅的版本仍要求非空
            if (m.isEmpty() && !Store.DEFAULT_M3U.isEmpty()) {
                Toast.makeText(this, "M3U 地址不能为空", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!Store.saveGrokKey(this, k)) {
                Toast.makeText(this, "Grok Key 保存失败，请重试", Toast.LENGTH_SHORT).show();
                return;
            }
            Store.save(this, m, e);
            // 使在途刷新失效并清缓存（含 ETag/Last-Modified），下次重新拉取
            ContentRepository.get(this).invalidate();
            Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show();
            finish();
        });

        // 只恢复地址，不动用户已经填写的 Grok Key
        findViewById(R.id.resetBtn).setOnClickListener(v -> {
            m3uEdit.setText(Store.DEFAULT_M3U);
            epgEdit.setText(Store.DEFAULT_EPG);
        });

        findViewById(R.id.aboutBtn).setOnClickListener(v ->
                startActivity(new Intent(this, AboutActivity.class)));
    }
}
