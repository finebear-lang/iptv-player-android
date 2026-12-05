package com.iptv.player;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class EpgChannelAdapter extends RecyclerView.Adapter<EpgChannelAdapter.VH> {
    public interface OnSelect { void onSelect(Channel ch); }

    private List<Channel> data;
    private final OnSelect cb;

    public EpgChannelAdapter(List<Channel> data, OnSelect cb) {
        this.data = data;
        this.cb = cb;
    }

    public void setData(List<Channel> data) {
        this.data = data;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_group, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Channel c = data.get(pos);
        h.text.setText(c.name);
        h.itemView.setOnClickListener(v -> cb.onSelect(c));
    }

    @Override
    public int getItemCount() { return data.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView text;
        VH(View v) {
            super(v);
            text = v.findViewById(R.id.groupText);
        }
    }
}
