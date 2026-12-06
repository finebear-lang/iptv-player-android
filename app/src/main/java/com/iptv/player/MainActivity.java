package com.iptv.player;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private List<Channel> allChannels = new ArrayList<>();
    private List<Channel> shownChannels = new ArrayList<>();
    private List<String> groups = new ArrayList<>();
    private List<Program> programs = new ArrayList<>();
    private String currentGroup = null;

    private RecyclerView groupList, channelGrid;
    private TextView statusText, titleText;
    private GroupAdapter groupAdapter;
    private ChannelAdapter channelAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        groupList = findViewById(R.id.groupList);
        channelGrid = findViewById(R.id.channelGrid);
        statusText = findViewById(R.id.statusText);
        titleText = findViewById(R.id.titleText);

        boolean portrait = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        groupList.setLayoutManager(new LinearLayoutManager(this,
                portrait ? LinearLayoutManager.HORIZONTAL : LinearLayoutManager.VERTICAL, false));
        groupAdapter = new GroupAdapter(groups, group -> {
            currentGroup = group;
            titleText.setText(group);
            applyFilter();
        });
        groupList.setAdapter(groupAdapter);

        channelGrid.setLayoutManager(new GridLayoutManager(this, portrait ? 2 : 3));
        channelAdapter = new ChannelAdapter(shownChannels, programs, channel -> {
            Intent i = new Intent(this, PlayerActivity.class);
            i.putExtra("name", channel.name);
            i.putExtra("url", channel.url);
            i.putStringArrayListExtra("urls", new java.util.ArrayList<>(channel.urls));
            i.putExtra("id", channel.id);
            startActivity(i);
        });
        channelGrid.setAdapter(channelAdapter);

        findViewById(R.id.settingsBtn).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.epgBtn).setOnClickListener(v ->
                startActivity(new Intent(this, EpgActivity.class)));
        View refresh = findViewById(R.id.refreshBtn);
        refresh.setOnClickListener(v -> loadAll(true));

        // 搜索框：在当前分组内过滤频道
        EditText search = findViewById(R.id.channelSearch);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                applyFilter();
            }
        });

        loadAll(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从设置页返回时重新加载：
        // 已有频道 -> 刷新；首次填完地址（列表还空）-> 也要能加载出来
        final String url = Store.m3u(this);
        if (!allChannels.isEmpty() || (url != null && !url.trim().isEmpty())) loadAll(false);
    }

    private void loadAll(boolean force) {
        final String m3uUrl = Store.m3u(this);
        if (m3uUrl == null || m3uUrl.trim().isEmpty()) {
            // 开源版不内置订阅地址：首次启动引导用户去设置页填写
            statusText.setText("请先在「设置」里填写订阅地址");
            Toast.makeText(this, "还没有订阅地址，先设置一下", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }
        statusText.setText(getString(R.string.loading));
        Loader.fetch(this, m3uUrl, "channels.m3u", m3u -> {
            List<Channel> parsed = M3uParser.parse(m3u);
            if (parsed.isEmpty()) {
                statusText.setText(getString(R.string.no_channels));
                return;
            }
            allChannels = parsed;
            Map<String, Boolean> gm = new LinkedHashMap<>();
            for (Channel c : allChannels) gm.put(c.group, true);
            groups = new ArrayList<>(gm.keySet());
            if (currentGroup == null || !groups.contains(currentGroup)) currentGroup = groups.get(0);
            titleText.setText(currentGroup);
            groupAdapter.setData(groups);
            applyFilter();
            statusText.setText("频道 " + allChannels.size() + " 个 · 点击观看");

            // 同时加载 EPG
            Loader.fetch(this, Store.epg(this), "epg.xml", xml -> {
                programs = EpgParser.parse(xml);
                channelAdapter.setPrograms(programs);
            });
        });
    }

    private void applyFilter() {
        EditText search = findViewById(R.id.channelSearch);
        String q = search.getText().toString().trim().toLowerCase();
        shownChannels.clear();
        for (Channel c : allChannels) {
            boolean inGroup = currentGroup == null || currentGroup.equals(c.group);
            boolean match = q.isEmpty() || c.name.toLowerCase().contains(q) || c.group.toLowerCase().contains(q);
            if (inGroup && match) shownChannels.add(c);
        }
        channelAdapter.setData(shownChannels, programs);
    }
}
