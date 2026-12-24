package com.iptv.player;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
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

    /** “正在播出”跨节目边界时自动刷新。 */
    private static final long NOW_TICK_MS = 30 * 1000L;

    private final List<Channel> allChannels = new ArrayList<>();
    private final List<Channel> shownChannels = new ArrayList<>();
    private final List<String> groups = new ArrayList<>();
    private EpgGuide guide = EpgGuide.EMPTY;
    private String currentGroup = null;

    private RecyclerView groupList, channelGrid;
    private TextView statusText, titleText;
    private GroupAdapter groupAdapter;
    private ChannelAdapter channelAdapter;
    private ContentRepository repo;
    private boolean promptedSettings = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ContentRepository.Observer contentObserver = this::refreshFromRepo;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            channelAdapter.refreshNow();
            handler.postDelayed(this, NOW_TICK_MS);
        }
    };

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
            applyFilter();
        });
        groupList.setAdapter(groupAdapter);

        channelGrid.setLayoutManager(new GridLayoutManager(this, portrait ? 2 : 3));
        channelAdapter = new ChannelAdapter(shownChannels, guide, channel -> {
            Intent i = new Intent(this, PlayerActivity.class);
            i.putExtra("name", channel.name);
            i.putExtra("url", channel.url);
            i.putExtra("radio", channel.radio);
            i.putExtra("id", channel.id);
            i.putExtra("sources", new java.util.ArrayList<>(channel.sources));
            startActivity(i);
        });
        channelGrid.setAdapter(channelAdapter);

        findViewById(R.id.settingsBtn).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.epgBtn).setOnClickListener(v ->
                startActivity(new Intent(this, EpgActivity.class)));
        View refresh = findViewById(R.id.refreshBtn);
        refresh.setOnClickListener(v -> {
            repo.ensureChannels(true);
            repo.ensurePrograms(true);
        });

        // 搜索框：跨分组过滤频道
        EditText search = findViewById(R.id.channelSearch);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                applyFilter();
            }
        });

        repo = ContentRepository.get(this);
        repo.addObserver(contentObserver);
    }

    @Override
    protected void onResume() {
        super.onResume();
        repo.ensureChannels(false);
        repo.ensurePrograms(false);
        refreshFromRepo();
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, NOW_TICK_MS);
        promptSettingsIfNeeded();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        repo.removeObserver(contentObserver);
        handler.removeCallbacksAndMessages(null);
    }

    private void promptSettingsIfNeeded() {
        if (promptedSettings) return;
        String url = Store.m3u(this);
        if ((url == null || url.trim().isEmpty()) && !Store.hasM3uSetting(this)) {
            promptedSettings = true;
            Toast.makeText(this, "还没有订阅地址，先设置一下", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
        }
    }

    private void refreshFromRepo() {
        List<Channel> latest = repo.channels();
        allChannels.clear();
        allChannels.addAll(latest);
        guide = repo.guide();

        Map<String, Boolean> gm = new LinkedHashMap<>();
        for (Channel c : allChannels) gm.put(c.group, true);
        groups.clear();
        groups.addAll(gm.keySet());
        if (currentGroup == null || !groups.contains(currentGroup)) {
            currentGroup = groups.isEmpty() ? null : groups.get(0);
        }
        groupAdapter.setData(new ArrayList<>(groups));
        applyFilter();
        updateStatus();
    }

    private void updateStatus() {
        String url = Store.m3u(this);
        if (url == null || url.trim().isEmpty()) {
            statusText.setText("请先在「设置」里填写订阅地址");
            return;
        }
        int n = allChannels.size();
        if (repo.channelsLoading()) {
            statusText.setText(n > 0 ? "频道 " + n + " 个 · 刷新中…" : getString(R.string.loading));
        } else if (repo.channelsError() != null) {
            statusText.setText(n > 0
                    ? "频道 " + n + " 个 · 刷新失败，显示缓存"
                    : "加载订阅失败，请检查网络或订阅地址");
        } else if (n == 0) {
            statusText.setText(getString(R.string.no_channels));
        } else {
            statusText.setText("频道 " + n + " 个 · 点击观看");
        }
    }

    private void applyFilter() {
        EditText search = findViewById(R.id.channelSearch);
        String q = search.getText().toString().trim().toLowerCase();
        boolean searching = !q.isEmpty();
        shownChannels.clear();
        for (Channel c : allChannels) {
            boolean match = !searching || c.name.toLowerCase().contains(q) || c.group.toLowerCase().contains(q);
            if (!match) continue;
            if (searching || currentGroup == null || currentGroup.equals(c.group)) shownChannels.add(c);
        }
        channelAdapter.setShowGroup(searching);
        channelAdapter.setData(shownChannels, guide);
        if (searching) {
            titleText.setText("搜索：" + q + " · " + shownChannels.size() + " 个频道");
        } else if (currentGroup != null) {
            titleText.setText(currentGroup);
        } else {
            titleText.setText(getString(R.string.channels));
        }
    }
}
