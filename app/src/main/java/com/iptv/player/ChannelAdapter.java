package com.iptv.player;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.VH> {
    public interface OnSelect { void onSelect(Channel channel); }

    private List<Channel> data;
    private EpgGuide guide = EpgGuide.EMPTY;
    private final OnSelect cb;
    private Map<Channel, String> nowMap = new HashMap<>();
    private boolean showGroup = false;

    public ChannelAdapter(List<Channel> data, EpgGuide guide, OnSelect cb) {
        this.data = data == null ? new ArrayList<>() : data;
        this.guide = guide == null ? EpgGuide.EMPTY : guide;
        this.cb = cb;
        buildNow();
    }

    public void setShowGroup(boolean show) {
        this.showGroup = show;
    }

    public void setData(List<Channel> data, EpgGuide guide) {
        this.data = data == null ? new ArrayList<>() : data;
        if (guide != null) this.guide = guide;
        buildNow();
        notifyDataSetChanged();
    }

    /** 节目时间跨过边界时刷新“正在播出”，不重建频道列表。 */
    public void refreshNow() {
        Map<Channel, String> old = new HashMap<>(nowMap);
        buildNow();
        if (!old.equals(nowMap)) notifyDataSetChanged();
    }

    private void buildNow() {
        nowMap.clear();
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                "yyyyMMddHHmm", java.util.Locale.ROOT);
        String cur = sdf.format(new java.util.Date());
        for (Channel c : data) {
            String title = guide.nowTitle(c, cur);
            if (title != null && !title.isEmpty()) nowMap.put(c, title);
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_channel, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Channel c = data.get(pos);
        if (h.name != null) h.name.setText(c.name);
        if (h.group != null) {
            h.group.setText(c.group);
            h.group.setVisibility(showGroup ? View.VISIBLE : View.GONE);
        }
        String n = nowMap.get(c);
        if (h.now != null) h.now.setText(n == null ? "" : n);
        h.itemView.setOnClickListener(v -> cb.onSelect(c));
    }

    @Override
    public int getItemCount() { return data.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView name, group, now;
        VH(View v) {
            super(v);
            name = v.findViewById(R.id.channelName);
            group = v.findViewById(R.id.channelGroup);
            now = v.findViewById(R.id.channelNow);
        }
    }
}
