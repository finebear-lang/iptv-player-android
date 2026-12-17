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
    private List<Program> programs;
    private final OnSelect cb;
    private Map<String, String> nowMap = new HashMap<>();
    private long now = System.currentTimeMillis();
    private boolean showGroup = false;

    public ChannelAdapter(List<Channel> data, List<Program> programs, OnSelect cb) {
        this.data = data == null ? new ArrayList<>() : data;
        this.programs = programs == null ? new ArrayList<>() : programs;
        this.cb = cb;
        buildNow();
    }

    public void setShowGroup(boolean show) {
        this.showGroup = show;
    }

    public void setData(List<Channel> data, List<Program> programs) {
        this.data = data;
        if (programs != null) this.programs = programs;
        buildNow();
        notifyDataSetChanged();
    }

    public void setPrograms(List<Program> programs) {
        this.programs = programs;
        buildNow();
        notifyDataSetChanged();
    }

    private void buildNow() {
        nowMap.clear();
        now = System.currentTimeMillis();
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyyMMddHHmm", java.util.Locale.ROOT);
        String cur = sdf.format(new java.util.Date(now));
        for (Program p : programs) {
            String s = stamp12(p.start);
            String e = stamp12(p.end);
            if (s.isEmpty() || e.isEmpty()) continue;
            if (s.compareTo(cur) <= 0 && cur.compareTo(e) < 0 && !nowMap.containsKey(p.channelId)) {
                nowMap.put(p.channelId, p.title);
            }
        }
    }

    private static String stamp12(String raw) {
        return raw != null && raw.length() >= 12 ? raw.substring(0, 12) : "";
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
        String n = nowMap.get(c.id);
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
