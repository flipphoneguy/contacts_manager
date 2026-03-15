package com.flipphoneguy.contactfix;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import java.util.List;

public class ContactAdapter extends ArrayAdapter<StandardContact> {

    public ContactAdapter(Context context, List<StandardContact> contacts) {
        super(context, 0, contacts);
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;

        if (convertView == null) {
            convertView = LayoutInflater.from(getContext())
                .inflate(R.layout.item_contact, parent, false);
            holder         = new ViewHolder();
            holder.avatar  = convertView.findViewById(R.id.contact_avatar);
            holder.name    = convertView.findViewById(R.id.contact_name);
            holder.detail  = convertView.findViewById(R.id.contact_detail);
            holder.number  = convertView.findViewById(R.id.contact_number);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        StandardContact c = getItem(position);
        if (c == null) return convertView;

        String displayName = c.getDisplayName();
        holder.name.setText(displayName);

        // Avatar: first letter of display name
        String initial = displayName.isEmpty() ? "?" : displayName.substring(0, 1).toUpperCase();
        holder.avatar.setText(initial);

        // First phone number preview
        if (!c.phones.isEmpty()) {
            holder.number.setText(c.phones.get(0)[0]);
            holder.number.setVisibility(View.VISIBLE);
        } else {
            holder.number.setVisibility(View.GONE);
        }

        // Detail line: "2 phones  ·  1 email  ·  Acme Corp"
        StringBuilder sb = new StringBuilder();
        int ph = c.phones.size();
        int em = c.emails.size();
        if (ph > 0) sb.append(ph).append(ph == 1 ? " phone" : " phones");
        if (em > 0) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(em).append(em == 1 ? " email" : " emails");
        }
        if (!c.orgCompany.isEmpty()) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(c.orgCompany);
        }
        if (sb.length() == 0) sb.append("No contact info");
        holder.detail.setText(sb.toString());

        return convertView;
    }

    private static class ViewHolder {
        TextView avatar;
        TextView name;
        TextView detail;
        TextView number;
    }
}
