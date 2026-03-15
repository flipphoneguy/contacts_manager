package com.flipphoneguy.contactfix;

import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.provider.ContactsContract;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ContactsProvider {

    private static final String TAG = "ContactsProvider";

    // =========================================================================
    // Read live contacts via ContactsContract (same schema as contacts2.db)
    // =========================================================================

    public List<StandardContact> readContacts(Context ctx) {
        List<StandardContact> result = new ArrayList<>();
        Map<Long, StandardContact> map = new HashMap<>();

        ContentResolver cr = ctx.getContentResolver();

        String[] projection = {
            ContactsContract.Data.RAW_CONTACT_ID,
            ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.DATA2,
            ContactsContract.Data.DATA3,
            ContactsContract.Data.DATA4,
            ContactsContract.Data.DATA5,
            ContactsContract.Data.DATA6,
            ContactsContract.Data.DATA7,
            ContactsContract.Data.DATA8,
            ContactsContract.Data.DATA9,
            ContactsContract.Data.DATA10,
            ContactsContract.Data.DATA15,
        };

        Cursor cur = cr.query(
            ContactsContract.Data.CONTENT_URI,
            projection,
            null, null,
            ContactsContract.Data.RAW_CONTACT_ID + " ASC");

        if (cur == null) return result;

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

            if (ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE.equals(mime)) {
                c.nameFn     = nn(d1);
                c.nameGiven  = nn(d2);
                c.nameFamily = nn(d3);
                c.namePrefix = nn(d4);
                c.nameMiddle = nn(d5);
                c.nameSuffix = nn(d6);

            } else if (ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE.equals(mime)) {
                if (d1 != null) {
                    int ti = safeInt(d2);
                    String ts;
                    switch (ti) {
                        case ContactsContract.CommonDataKinds.Phone.TYPE_HOME:   ts = "HOME";  break;
                        case ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE: ts = "CELL";  break;
                        case ContactsContract.CommonDataKinds.Phone.TYPE_WORK:   ts = "WORK";  break;
                        case ContactsContract.CommonDataKinds.Phone.TYPE_MAIN:   ts = "MAIN";  break;
                        default: ts = "VOICE"; break;
                    }
                    c.addPhone(d1, ts);
                }
            } else if (ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE.equals(mime)) {
                if (d1 != null) c.addEmail(d1, "INTERNET");

            } else if (ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE.equals(mime)) {
                String street = nn(d4); String city = nn(d7);
                if (street.isEmpty() && city.isEmpty() && d1 != null) street = d1;
                int ai = safeInt(d2);
                String at = ai == ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK  ? "WORK"
                          : ai == ContactsContract.CommonDataKinds.StructuredPostal.TYPE_OTHER ? "OTHER"
                          : "HOME";
                c.addAddress(street, city, nn(d8), nn(d9), nn(d10), at);

            } else if (ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE.equals(mime)) {
                c.orgCompany = nn(d1);
                c.orgTitle   = nn(d4);

            } else if (ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE.equals(mime)) {
                if (d1 != null) c.note = d1;

            } else if (ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE.equals(mime)) {
                if (d1 != null && !c.urls.contains(d1)) c.urls.add(d1);

            } else if (ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE.equals(mime)) {
                if (d15 != null) { c.photo = d15; c.photoType = "JPEG"; }
            }
        }
        cur.close();

        for (StandardContact c : map.values()) {
            if (c.hasData()) result.add(c);
        }
        return result;
    }

    // =========================================================================
    // Write contacts back to device ContactsContract
    // =========================================================================

    public int importContacts(Context ctx, List<StandardContact> contacts, int countryCode) {
        int count = 0;
        ContentResolver cr = ctx.getContentResolver();

        for (StandardContact c : contacts) {
            try {
                ArrayList<ContentProviderOperation> ops = new ArrayList<>();
                final int rawIdx = 0;

                // 1. New raw contact (no account → "Phone" account)
                ops.add(ContentProviderOperation
                    .newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build());

                // 2. Structured name
                ops.add(ContentProviderOperation
                    .newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawIdx)
                    .withValue(ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                        c.getDisplayName())
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,   c.nameGiven)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME,  c.nameFamily)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,  c.nameMiddle)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.PREFIX,       c.namePrefix)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.SUFFIX,       c.nameSuffix)
                    .build());

                // 3. Phones
                for (String[] p : c.phones) {
                    String num = CountryCodeHelper.apply(p[0], countryCode);
                    int pt = phoneTypeOf(p[1]);
                    ops.add(ContentProviderOperation
                        .newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawIdx)
                        .withValue(ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, num)
                        .withValue(ContactsContract.CommonDataKinds.Phone.TYPE,   pt)
                        .build());
                }

                // 4. Emails
                for (String[] e : c.emails) {
                    ops.add(ContentProviderOperation
                        .newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawIdx)
                        .withValue(ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, e[0])
                        .withValue(ContactsContract.CommonDataKinds.Email.TYPE,
                            ContactsContract.CommonDataKinds.Email.TYPE_OTHER)
                        .build());
                }

                // 5. Org
                if (!c.orgCompany.isEmpty() || !c.orgTitle.isEmpty()) {
                    ops.add(ContentProviderOperation
                        .newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawIdx)
                        .withValue(ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Organization.COMPANY, c.orgCompany)
                        .withValue(ContactsContract.CommonDataKinds.Organization.TITLE,   c.orgTitle)
                        .build());
                }

                // 6. Note
                if (!c.note.isEmpty()) {
                    ops.add(ContentProviderOperation
                        .newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawIdx)
                        .withValue(ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Note.NOTE, c.note)
                        .build());
                }

                cr.applyBatch(ContactsContract.AUTHORITY, ops);
                count++;

            } catch (Exception e) {
                Log.e(TAG, "Error importing contact '" + c.getDisplayName() + "': " + e.getMessage());
            }
        }
        return count;
    }

    // =========================================================================
    private int phoneTypeOf(String t) {
        if (t == null) return ContactsContract.CommonDataKinds.Phone.TYPE_OTHER;
        switch (t.toUpperCase()) {
            case "HOME":   return ContactsContract.CommonDataKinds.Phone.TYPE_HOME;
            case "CELL":
            case "MOBILE": return ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE;
            case "WORK":   return ContactsContract.CommonDataKinds.Phone.TYPE_WORK;
            case "MAIN":   return ContactsContract.CommonDataKinds.Phone.TYPE_MAIN;
            default:       return ContactsContract.CommonDataKinds.Phone.TYPE_OTHER;
        }
    }

    private String nn(String s) { return s != null ? s : ""; }
    private int safeInt(String s) {
        if (s == null) return 0;
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }
}
