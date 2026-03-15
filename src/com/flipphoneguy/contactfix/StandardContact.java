package com.flipphoneguy.contactfix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class StandardContact {

    public static final int STRICT_EXACT  = 0;
    public static final int STRICT_PHONES = 1;
    public static final int STRICT_NAME   = 2;

    public String nameFamily = "";
    public String nameGiven  = "";
    public String nameMiddle = "";
    public String namePrefix = "";
    public String nameSuffix = "";
    public String nameFn     = "";

    public List<String[]> phones    = new ArrayList<>();
    public List<String[]> emails    = new ArrayList<>();
    public List<String[]> addresses = new ArrayList<>();
    public List<String>   urls      = new ArrayList<>();

    public String orgCompany = "";
    public String orgTitle   = "";
    public String note       = "";
    public byte[] photo      = null;
    public String photoType  = "JPEG";

    public void addPhone(String number, String type) {
        if (number == null) return;
        String clean = number.trim();
        if (clean.isEmpty()) return;
        String t = (type == null || type.trim().isEmpty()) ? "VOICE" : type.trim().toUpperCase();
        for (String[] p : phones) if (p[0].equals(clean) && p[1].equals(t)) return;
        phones.add(new String[]{clean, t});
    }

    public void addEmail(String email, String type) {
        if (email == null) return;
        String clean = email.trim();
        if (clean.isEmpty()) return;
        String t = (type == null || type.trim().isEmpty()) ? "INTERNET" : type.trim().toUpperCase();
        for (String[] e : emails) if (e[0].equalsIgnoreCase(clean)) return;
        emails.add(new String[]{clean, t});
    }

    public void addAddress(String street, String city, String region,
                           String zip, String country, String type) {
        String t = (type == null || type.trim().isEmpty()) ? "HOME" : type.trim().toUpperCase();
        addresses.add(new String[]{
            street  != null ? street  : "",
            city    != null ? city    : "",
            region  != null ? region  : "",
            zip     != null ? zip     : "",
            country != null ? country : "",
            t
        });
    }

    /**
     * Returns one or more dedup keys for this contact.
     * Multiple keys are returned in STRICT_PHONES mode — one per phone number —
     * so that sharing ANY phone with another contact counts as a duplicate.
     */
    public List<String> fingerprintKeys(int strictness) {
        List<String> keys = new ArrayList<>();
        switch (strictness) {
            case STRICT_PHONES:
                if (!phones.isEmpty()) {
                    for (String[] p : phones) keys.add("TEL:" + normalisePhone(p[0]));
                } else {
                    keys.add(exactFingerprint());
                }
                break;
            case STRICT_NAME:
                String name = getDisplayName().toLowerCase().trim();
                if (!name.isEmpty() && !name.equals("unnamed contact")) {
                    keys.add("NAME:" + name);
                } else {
                    keys.add(exactFingerprint());
                }
                break;
            default:
                keys.add(exactFingerprint());
                break;
        }
        return keys;
    }

    private String exactFingerprint() {
        StringBuilder sig = new StringBuilder();
        sig.append("N:")
           .append(nameFamily.trim()).append('|')
           .append(nameGiven.trim()).append('|')
           .append(nameMiddle.trim()).append('|')
           .append(namePrefix.trim()).append('|')
           .append(nameSuffix.trim());

        List<String> ps = new ArrayList<>();
        for (String[] p : phones) ps.add(normalisePhone(p[0]));
        Collections.sort(ps);
        sig.append("||TEL:");
        for (int i = 0; i < ps.size(); i++) { if (i > 0) sig.append(','); sig.append(ps.get(i)); }

        List<String> es = new ArrayList<>();
        for (String[] e : emails) es.add(e[0].toLowerCase().trim());
        Collections.sort(es);
        sig.append("||EMAIL:");
        for (int i = 0; i < es.size(); i++) { if (i > 0) sig.append(','); sig.append(es.get(i)); }

        sig.append("||ORG:").append(orgCompany.trim()).append('|').append(orgTitle.trim());
        return sig.toString();
    }

    private String normalisePhone(String raw) {
        String d = raw.replaceAll("[^0-9]", "");
        if (d.length() == 11 && d.startsWith("1")) d = d.substring(1);
        return d;
    }

    public String getDisplayName() {
        if (!nameFn.isEmpty()) return nameFn;
        StringBuilder sb = new StringBuilder();
        if (!namePrefix.isEmpty()) sb.append(namePrefix).append(' ');
        if (!nameGiven.isEmpty())  sb.append(nameGiven).append(' ');
        if (!nameMiddle.isEmpty()) sb.append(nameMiddle).append(' ');
        if (!nameFamily.isEmpty()) sb.append(nameFamily).append(' ');
        if (!nameSuffix.isEmpty()) sb.append(nameSuffix);
        String r = sb.toString().trim();
        return r.isEmpty() ? "Unnamed Contact" : r;
    }

    public boolean hasData() {
        return !nameFamily.isEmpty() || !nameGiven.isEmpty() || !nameFn.isEmpty()
            || !phones.isEmpty() || !emails.isEmpty() || !note.isEmpty() || !addresses.isEmpty();
    }
}
