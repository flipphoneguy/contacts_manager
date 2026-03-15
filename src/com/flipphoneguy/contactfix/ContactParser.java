package com.flipphoneguy.contactfix;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ContactParser {

    private static final String TAG = "ContactParser";

    // =========================================================================
    // VCF parser
    // =========================================================================

    public List<StandardContact> parseVcf(InputStream in) {
        List<StandardContact> result = new ArrayList<>();
        try {
            // Read all lines; try UTF-8, fall back to latin-1
            List<String> rawLines = readLines(in);

            // RFC 2425 line-unfolding: continuation lines start with SPACE or TAB
            List<String> lines = new ArrayList<>();
            for (String raw : rawLines) {
                if ((raw.startsWith(" ") || raw.startsWith("\t")) && !lines.isEmpty()) {
                    int last = lines.size() - 1;
                    lines.set(last, lines.get(last) + raw.substring(1));
                } else {
                    lines.add(raw.trim());
                }
            }

            StandardContact current = null;

            for (String line : lines) {
                if (line.isEmpty()) continue;

                if (line.equalsIgnoreCase("BEGIN:VCARD")) {
                    current = new StandardContact();
                    continue;
                }
                if (line.equalsIgnoreCase("END:VCARD")) {
                    if (current != null && current.hasData()) result.add(current);
                    current = null;
                    continue;
                }
                if (current == null || !line.contains(":")) continue;

                int colonIdx = line.indexOf(':');
                String keyPart = line.substring(0, colonIdx);
                String value   = line.substring(colonIdx + 1);

                // Quoted-Printable decoding
                if (keyPart.toUpperCase().contains("ENCODING=QUOTED-PRINTABLE")) {
                    value = decodeQP(value);
                }

                // Split "TAG;PARAM1;PARAM2" into tag + params array
                String[] keyParts = keyPart.split(";", -1);
                String tag = keyParts[0].toUpperCase().trim();

                // Collect TYPE params
                String typeParam = "";
                for (int i = 1; i < keyParts.length; i++) {
                    String p = keyParts[i].toUpperCase().trim();
                    if (p.startsWith("TYPE=")) {
                        typeParam = p.substring(5);
                    } else if (p.equals("CELL") || p.equals("HOME") || p.equals("WORK")
                            || p.equals("VOICE") || p.equals("MAIN") || p.equals("OTHER")) {
                        typeParam = p;
                    }
                }

                switch (tag) {
                    case "N": {
                        String[] parts = value.split(";", -1);
                        current.nameFamily = unescape(get(parts, 0));
                        current.nameGiven  = unescape(get(parts, 1));
                        current.nameMiddle = unescape(get(parts, 2));
                        current.namePrefix = unescape(get(parts, 3));
                        current.nameSuffix = unescape(get(parts, 4));
                        break;
                    }
                    case "FN":
                        current.nameFn = unescape(value);
                        break;

                    case "TEL":
                        current.addPhone(value, typeParam.isEmpty() ? "VOICE" : typeParam);
                        break;

                    case "EMAIL":
                        current.addEmail(value, "INTERNET");
                        break;

                    case "ORG": {
                        String[] parts = value.split(";", 2);
                        current.orgCompany = unescape(parts[0]);
                        current.orgTitle   = parts.length > 1 ? unescape(parts[1]) : "";
                        break;
                    }
                    case "TITLE":
                        if (current.orgTitle.isEmpty()) current.orgTitle = unescape(value);
                        break;

                    case "NOTE":
                        current.note = value.replace("\\n", "\n").replace("\\N", "\n");
                        break;

                    case "URL":
                        if (!current.urls.contains(value)) current.urls.add(value);
                        break;

                    case "ADR": {
                        // ;;Street;City;Region;PostCode;Country
                        String[] parts = value.split(";", -1);
                        while (parts.length < 7)
                            parts = Arrays.copyOf(parts, parts.length + 1);
                        String aType = typeParam.isEmpty() ? "HOME" : typeParam;
                        current.addAddress(
                            unescape(parts[2]), unescape(parts[3]),
                            unescape(parts[4]), unescape(parts[5]),
                            unescape(parts[6]), aType);
                        break;
                    }
                    case "PHOTO": {
                        try {
                            String b64 = value.replaceAll("\\s", "");
                            current.photo     = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                            current.photoType = "JPEG";
                        } catch (Exception ignored) {}
                        break;
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "parseVcf error: " + e.getMessage());
        }
        return result;
    }

    // =========================================================================
    // contacts2.db parser (identical schema to Android's contacts provider)
    // =========================================================================

    public List<StandardContact> parseDb(String dbPath) {
        List<StandardContact> result = new ArrayList<>();
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(
                dbPath, null, SQLiteDatabase.OPEN_READONLY);

            String sql =
                "SELECT data.raw_contact_id, mimetypes.mimetype," +
                "  data.data1, data.data2, data.data3, data.data4," +
                "  data.data5, data.data6, data.data7, data.data8," +
                "  data.data9, data.data10, data.data15 " +
                "FROM data " +
                "JOIN mimetypes ON data.mimetype_id = mimetypes._id " +
                "JOIN raw_contacts ON data.raw_contact_id = raw_contacts._id " +
                "WHERE data.raw_contact_id IS NOT NULL " +
                "ORDER BY data.raw_contact_id";

            Map<Long, StandardContact> map = new HashMap<>();
            Cursor cur = db.rawQuery(sql, null);

            while (cur.moveToNext()) {
                long   cid  = cur.getLong(0);
                String mime = cur.getString(1);
                String d1   = cur.getString(2);
                String d2   = cur.getString(3);
                String d3   = cur.getString(4);
                String d4   = cur.getString(5);
                String d5   = cur.getString(6);
                String d6   = cur.getString(7);
                String d7   = cur.getString(8);
                String d8   = cur.getString(9);
                String d9   = cur.getString(10);
                String d10  = cur.getString(11);
                byte[] d15  = cur.getBlob(12);

                if (!map.containsKey(cid)) map.put(cid, new StandardContact());
                StandardContact c = map.get(cid);

                switch (mime) {
                    case "vnd.android.cursor.item/name":
                        c.nameFn     = orEmpty(d1);
                        c.nameGiven  = orEmpty(d2);
                        c.nameFamily = orEmpty(d3);
                        c.namePrefix = orEmpty(d4);
                        c.nameMiddle = orEmpty(d5);
                        c.nameSuffix = orEmpty(d6);
                        break;

                    case "vnd.android.cursor.item/phone_v2":
                        if (d1 != null) {
                            int ti = safeInt(d2);
                            String ts;
                            switch (ti) {
                                case 1:  ts = "HOME"; break;
                                case 2:  ts = "CELL"; break;
                                case 3:  ts = "WORK"; break;
                                case 12: ts = "MAIN"; break;
                                default: ts = "VOICE"; break;
                            }
                            c.addPhone(d1, ts);
                        }
                        break;

                    case "vnd.android.cursor.item/email_v2":
                        if (d1 != null) c.addEmail(d1, "INTERNET");
                        break;

                    case "vnd.android.cursor.item/postal-address_v2": {
                        String street = orEmpty(d4);
                        String city   = orEmpty(d7);
                        String region = orEmpty(d8);
                        String pc     = orEmpty(d9);
                        String country= orEmpty(d10);
                        if (street.isEmpty() && city.isEmpty() && d1 != null) street = d1;
                        int ai = safeInt(d2);
                        String at = ai == 2 ? "WORK" : ai == 3 ? "OTHER" : "HOME";
                        c.addAddress(street, city, region, pc, country, at);
                        break;
                    }
                    case "vnd.android.cursor.item/organization":
                        c.orgCompany = orEmpty(d1);
                        c.orgTitle   = orEmpty(d4);
                        break;

                    case "vnd.android.cursor.item/note":
                        if (d1 != null) c.note = d1;
                        break;

                    case "vnd.android.cursor.item/website":
                        if (d1 != null && !c.urls.contains(d1)) c.urls.add(d1);
                        break;

                    case "vnd.android.cursor.item/photo":
                        if (d15 != null) { c.photo = d15; c.photoType = "JPEG"; }
                        break;
                }
            }
            cur.close();

            for (StandardContact c : map.values()) {
                if (c.hasData()) result.add(c);
            }

        } catch (Exception e) {
            Log.e(TAG, "parseDb error: " + e.getMessage());
        } finally {
            if (db != null) db.close();
        }
        return result;
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    private List<String> readLines(InputStream in) throws IOException {
        // Try UTF-8 first; on failure re-read as latin-1
        byte[] data = readAllBytes(in);
        String text;
        try {
            text = new String(data, "UTF-8");
        } catch (Exception e) {
            text = new String(data, "ISO-8859-1");
        }
        return Arrays.asList(text.split("\r?\n"));
    }

    private byte[] readAllBytes(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        return bos.toByteArray();
    }

    private String decodeQP(String input) {
        try {
            byte[] src = input.getBytes("US-ASCII");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            for (int i = 0; i < src.length; i++) {
                if (src[i] == '=' && i + 2 < src.length) {
                    try {
                        int val = Integer.parseInt(
                            new String(src, i + 1, 2, "US-ASCII"), 16);
                        bos.write(val);
                        i += 2;
                    } catch (Exception ex) {
                        bos.write(src[i]);
                    }
                } else if (src[i] != '\r' && src[i] != '\n') {
                    bos.write(src[i]);
                }
            }
            return bos.toString("UTF-8");
        } catch (Exception e) {
            return input;
        }
    }

    private String unescape(String s) {
        if (s == null) return "";
        return s.replace("\\;", ";")
                .replace("\\,", ",")
                .replace("\\n", "\n")
                .replace("\\N", "\n")
                .replace("\\\\", "\\");
    }

    private String get(String[] arr, int i) {
        return (i < arr.length) ? arr[i] : "";
    }

    private String orEmpty(String s) {
        return s != null ? s : "";
    }

    private int safeInt(String s) {
        if (s == null) return 0;
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }
}
