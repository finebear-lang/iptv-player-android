package com.iptv.player;

import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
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

    /** 订阅 / EPG 的后台自动刷新间隔；到点后下次进入/回到前台才刷新。 */
    private static final long AUTO_REFRESH_MS = 5 * 60 * 1000L;

    private List<Channel> allChannels = new ArrayList<>();
    private List<Channel> shownChannels = new ArrayList<>();
    private List<String> groups = new ArrayList<>();
    private List<Program> programs = new ArrayList<>();
    private String currentGroup = null;

    private RecyclerView groupList, channelGrid;
    private TextView statusText, titleText;
    private GroupAdapter groupAdapter;
    private ChannelAdapter channelAdapter;

    private String loadedM3uUrl = null;
    private String loadedEpgUrl = null;
    private String lastM3uText = null;
    private String lastEpgText = null;
    private long lastM3uNetAt = 0;
    private long lastEpgNetAt = 0;
    private int m3uSeq = 0;
    private int epgSeq = 0;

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
        channelAdapter = new ChannelAdapter(shownChannels, programs, channel -> {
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
        refresh.setOnClickListener(v -> loadAll(true));

        // 搜索框：跨分组过滤频道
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
        // 从设置页返回时重新加载；若只是从播放页返回，内部节流会跳过网络刷新
        String url = Store.m3u(this);
        if (url != null && !url.trim().isEmpty()) loadAll(false);
    }

    private void loadAll(boolean force) {
        final String m3uUrl = Store.m3u(this) == null ? "" : Store.m3u(this).trim();
        if (m3uUrl.isEmpty()) {
            // 开源版不内置订阅地址：首次启动引导用户去设置页填写
            statusText.setText("请先在「设置」里填写订阅地址");
            Toast.makeText(this, "还没有订阅地址，先设置一下", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }
        final boolean urlChanged = !m3uUrl.equals(loadedM3uUrl);

        // 1) 先用本地缓存立即显示，不等网络
        if (urlChanged || lastM3uText == null) {
            String cached = Loader.readCacheString(this, "channels.m3u");
            if (!cached.isEmpty()) {
                renderM3u(cached);
            } else {
                statusText.setText(getString(R.string.loading));
            }
        }

        // 2) 需要时后台刷新（成功才覆盖界面）
        boolean cacheMissing = !Loader.hasCache(this, "channels.m3u");
        long now = SystemClock.elapsedRealtime();
        if (force || urlChanged || cacheMissing || now - lastM3uNetAt > AUTO_REFRESH_MS) {
            lastM3uNetAt = now;
            loadedM3uUrl = m3uUrl;
            final int seq = ++m3uSeq;
            Loader.refresh(this, m3uUrl, "channels.m3u", new Loader.RefreshCallback() {
                @Override public void changed(String content) {
                    if (seq != m3uSeq || isFinishing() || isDestroyed()) return;
                    renderM3u(content);
                }

                @Override public void notModified() {
                    if (seq != m3uSeq || isFinishing() || isDestroyed()) return;
                    if (allChannels.isEmpty()) {
                        statusText.setText(getString(R.string.no_channels));
                    } else {
                        statusText.setText("频道 " + allChannels.size() + " 个 · 已是最新");
                    }
                }

                @Override public void failed(String reason) {
                    if (seq != m3uSeq || isFinishing() || isDestroyed()) return;
                    if (allChannels.isEmpty()) {
                        statusText.setText("加载订阅失败，请检查网络或订阅地址");
                    } else {
                        statusText.setText("频道 " + allChannels.size() + " 个 · 刷新失败，显示缓存");
                    }
                }
            });
        } else if (!allChannels.isEmpty()) {
            statusText.setText("频道 " + allChannels.size() + " 个 · 点击观看");
        }

        loadEpg(force);
    }

    private void renderM3u(String content) {
        if (content == null) return;
        if (content.equals(lastM3uText) && !allChannels.isEmpty()) {
            statusText.setText("频道 " + allChannels.size() + " 个 · 点击观看");
            return;
        }
        lastM3uText = content;
        List<Channel> parsed = M3uParser.parse(content);
        if (parsed.isEmpty()) {
            if (allChannels.isEmpty()) statusText.setText(getString(R.string.no_channels));
            return;
        }
        allChannels = parsed;
        Map<String, Boolean> gm = new LinkedHashMap<>();
        for (Channel c : allChannels) gm.put(c.group, true);
        groups = new ArrayList<>(gm.keySet());
        if (currentGroup == null || !groups.contains(currentGroup)) currentGroup = groups.get(0);
        groupAdapter.setData(groups);
        applyFilter();
        statusText.setText("频道 " + allChannels.size() + " 个 · 点击观看");
    }

    private void loadEpg(boolean force) {
        final String epgUrl = Store.epg(this) == null ? "" : Store.epg(this).trim();
        if (epgUrl.isEmpty()) return;
        final boolean urlChanged = !epgUrl.equals(loadedEpgUrl);

        if (urlChanged || lastEpgText == null) {
            String cached = Loader.readCacheString(this, "epg.xml");
            if (!cached.isEmpty()) renderEpg(cached);
        }

        boolean cacheMissing = !Loader.hasCache(this, "epg.xml");
        long now = SystemClock.elapsedRealtime();
        if (force || urlChanged || cacheMissing || now - lastEpgNetAt > AUTO_REFRESH_MS) {
            lastEpgNetAt = now;
            loadedEpgUrl = epgUrl;
            final int seq = ++epgSeq;
            Loader.refresh(this, epgUrl, "epg.xml", new Loader.RefreshCallback() {
                @Override public void changed(String content) {
                    if (seq != epgSeq || isFinishing() || isDestroyed()) return;
                    renderEpg(content);
                }

                @Override public void notModified() {}

                @Override public void failed(String reason) {}
            });
        }
    }

    private void renderEpg(String content) {
        if (content == null || content.equals(lastEpgText)) return;
        lastEpgText = content;
        programs = EpgParser.parse(content);
        channelAdapter.setPrograms(programs);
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
        channelAdapter.setData(shownChannels, programs);
        if (searching) {
            titleText.setText("搜索：" + q + " · " + shownChannels.size() + " 个频道");
        } else if (currentGroup != null) {
            titleText.setText(currentGroup);
        }
    }
}
