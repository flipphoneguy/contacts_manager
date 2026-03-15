package com.flipphoneguy.contactfix;

import android.util.Base64;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.util.List;

public class VcfWriter {

    /** Writes contacts to the given OutputStream as VCF 3.0 (UTF-8). */
    public boolean write(List<StandardContact> contacts,
                         OutputStream out,
                         int countryCode) {
        try {
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(out, "UTF-8"));
            for (StandardContact c : contacts) {
                w.write("BEGIN:VCARD\r\n");
                w.write("VERSION:3.0\r\n");

                // N: Family;Given;Middle;Prefix;Suffix
                w.write("N:" + esc(c.nameFamily) + ";" + esc(c.nameGiven) + ";"
                      + esc(c.nameMiddle) + ";" + esc(c.namePrefix) + ";"
                      + esc(c.nameSuffix) + "\r\n");

                // FN: formatted name (reconstruct if missing)
                String fn = c.nameFn;
                if (fn.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    appendIfNot(sb, c.namePrefix);
                    appendIfNot(sb, c.nameGiven);
                    appendIfNot(sb, c.nameMiddle);
                    appendIfNot(sb, c.nameFamily);
                    appendIfNot(sb, c.nameSuffix);
                    fn = sb.toString().trim();
                }
                w.write("FN:" + fn + "\r\n");

                // Phones
                for (String[] p : c.phones) {
                    String num = CountryCodeHelper.apply(p[0], countryCode);
                    w.write("TEL;TYPE=" + p[1] + ":" + num + "\r\n");
                }

                // Emails
                for (String[] e : c.emails) {
                    w.write("EMAIL;TYPE=" + e[1] + ":" + e[0] + "\r\n");
                }

                // Addresses
                for (String[] a : c.addresses) {
                    String adrVal = ";;" + esc(a[0]) + ";" + esc(a[1]) + ";"
                                  + esc(a[2]) + ";" + esc(a[3]) + ";" + esc(a[4]);
                    w.write("ADR;TYPE=" + a[5] + ":" + adrVal + "\r\n");
                }

                // Org
                if (!c.orgCompany.isEmpty() || !c.orgTitle.isEmpty()) {
                    w.write("ORG:" + esc(c.orgCompany) + ";" + esc(c.orgTitle) + "\r\n");
                }
                if (!c.orgTitle.isEmpty()) {
                    w.write("TITLE:" + esc(c.orgTitle) + "\r\n");
                }

                // Note
                if (!c.note.isEmpty()) {
                    w.write("NOTE:" + c.note.replace("\n", "\\n") + "\r\n");
                }

                // URLs
                for (String url : c.urls) {
                    w.write("URL:" + url + "\r\n");
                }

                // Photo
                if (c.photo != null) {
                    String b64 = Base64.encodeToString(c.photo, Base64.NO_WRAP);
                    w.write("PHOTO;ENCODING=b;TYPE=" + c.photoType + ":" + b64 + "\r\n");
                }

                w.write("END:VCARD\r\n");
            }
            w.flush();
            w.close();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace(";",  "\\;")
                .replace(",",  "\\,")
                .replace("\n", "\\n");
    }

    private void appendIfNot(StringBuilder sb, String s) {
        if (s != null && !s.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(s);
        }
    }
}
