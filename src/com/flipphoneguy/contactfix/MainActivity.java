package com.flipphoneguy.contactfix;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int REQ_VCF_OPEN   = 1;
    private static final int REQ_DB_OPEN    = 2;
    private static final int REQ_VCF_SAVE   = 3;
    private static final int REQ_PERM_READ  = 10;
    private static final int REQ_PERM_WRITE = 11;

    // Import section views (LinearLayouts acting as buttons)
    private View     importSection;
    private View     btnImportVcf;
    private View     btnImportDb;
    private View     btnFromDevice;

    // Result section views
    private View         resultSection;
    private TextView     summaryText;
    private ListView     contactList;
    private Button       btnExport;
    private Button       btnToDevice;
    private Button       btnClear;

    // Shared
    private ProgressBar progressBar;
    private TextView    statusText;

    // Data
    private final List<StandardContact> processedContacts = new ArrayList<>();
    private final List<String>          removedNames      = new ArrayList<>();
    private ContactAdapter adapter;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    // =========================================================================
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        importSection  = findViewById(R.id.import_section);
        btnImportVcf   = findViewById(R.id.btn_import_vcf);
        btnImportDb    = findViewById(R.id.btn_import_db);
        btnFromDevice  = findViewById(R.id.btn_from_device);
        resultSection  = findViewById(R.id.result_section);
        summaryText    = findViewById(R.id.summary_text);
        contactList    = findViewById(R.id.contact_list);
        btnExport      = findViewById(R.id.btn_export);
        btnToDevice    = findViewById(R.id.btn_to_device);
        btnClear       = findViewById(R.id.btn_new_import);
        progressBar    = findViewById(R.id.progress_bar);
        statusText     = findViewById(R.id.status_text);

        progressBar.setVisibility(View.GONE);
        resultSection.setVisibility(View.GONE);

        adapter = new ContactAdapter(this, processedContacts);
        contactList.setAdapter(adapter);

        findViewById(R.id.btn_settings).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });

        btnImportVcf.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("*/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i, REQ_VCF_OPEN);
            }
        });

        btnImportDb.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("*/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i, REQ_DB_OPEN);
            }
        });

        btnFromDevice.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { requestReadContactsPermission(); }
        });

        btnExport.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { maybeShowDupesBeforeExport(); }
        });

        btnToDevice.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { maybeShowDupesBeforeImportToDevice(); }
        });

        btnClear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmClear(); }
        });

        contactList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                showContactDetail(processedContacts.get(pos));
            }
        });
    }

    // =========================================================================
    // onActivityResult
    // =========================================================================

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        final Uri uri = data.getData();
        if (uri == null) return;

        if (requestCode == REQ_VCF_OPEN) {
            processInBackground(new Runnable() {
                @Override public void run() {
                    try {
                        InputStream is = getContentResolver().openInputStream(uri);
                        List<StandardContact> raw = new ContactParser().parseVcf(is);
                        is.close();
                        mergeAndProcess(raw);
                    } catch (Exception e) {
                        showError("Could not read VCF:\n" + e.getMessage());
                    }
                }
            });

        } else if (requestCode == REQ_DB_OPEN) {
            processInBackground(new Runnable() {
                @Override public void run() {
                    try {
                        java.io.File tmp = new java.io.File(getCacheDir(), "contacts_tmp.db");
                        InputStream is = getContentResolver().openInputStream(uri);
                        java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp);
                        byte[] buf = new byte[8192]; int n;
                        while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                        is.close(); fos.close();
                        List<StandardContact> raw = new ContactParser().parseDb(tmp.getAbsolutePath());
                        tmp.delete();
                        mergeAndProcess(raw);
                    } catch (Exception e) {
                        showError("Could not read DB:\n" + e.getMessage());
                    }
                }
            });

        } else if (requestCode == REQ_VCF_SAVE) {
            doSaveVcf(uri);
        }
    }

    // =========================================================================
    // Processing — merge new contacts into the existing set, then dedup all
    // =========================================================================

    private void processInBackground(final Runnable task) {
        setLoadingState(true);
        new Thread(task).start();
    }

    /**
     * Adds newContacts to the existing processedContacts list, re-deduplicates
     * the whole combined set according to the current strictness setting, and
     * updates the UI. Called from a background thread.
     */
    private void mergeAndProcess(final List<StandardContact> newContacts) {
        final int strictness = getDedupeStrictness();

        // Combine existing + new
        List<StandardContact> combined = new ArrayList<>(processedContacts);
        combined.addAll(newContacts);

        Set<String> seenKeys   = new HashSet<>();
        List<StandardContact> unique  = new ArrayList<>();
        List<String>          removed = new ArrayList<>();

        for (StandardContact c : combined) {
            List<String> keys = c.fingerprintKeys(strictness);

            // Check if ANY of this contact's keys has been seen before
            boolean isDupe = false;
            for (String k : keys) {
                if (seenKeys.contains(k)) { isDupe = true; break; }
            }

            if (isDupe) {
                removed.add(c.getDisplayName());
            } else {
                // Register all keys for this contact
                seenKeys.addAll(keys);
                unique.add(c);
            }
        }

        final List<StandardContact> finalUnique  = unique;
        final List<String>          finalRemoved = removed;

        mainHandler.post(new Runnable() {
            @Override public void run() {
                processedContacts.clear();
                processedContacts.addAll(finalUnique);
                removedNames.clear();
                removedNames.addAll(finalRemoved);
                adapter.notifyDataSetChanged();
                updateResultSection();
                setLoadingState(false);

                // Show result section (keep import section visible for adding more sources)
                resultSection.setVisibility(View.VISIBLE);
                statusText.setText("");
            }
        });
    }

    private void updateResultSection() {
        String summary = processedContacts.size() + " contact" +
                         (processedContacts.size() == 1 ? "" : "s");
        if (!removedNames.isEmpty()) {
            summary += "  ·  " + removedNames.size() + " duplicate" +
                       (removedNames.size() == 1 ? "" : "s") + " removed";
        }
        summaryText.setText(summary);
    }

    private void setLoadingState(final boolean loading) {
        mainHandler.post(new Runnable() {
            @Override public void run() {
                progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
                statusText.setText(loading ? "Processing…" : "");
                btnImportVcf.setEnabled(!loading);
                btnImportDb.setEnabled(!loading);
                btnFromDevice.setEnabled(!loading);
            }
        });
    }

    private void showError(final String msg) {
        mainHandler.post(new Runnable() {
            @Override public void run() {
                setLoadingState(false);
                Toast.makeText(MainActivity.this, "Error: " + msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void confirmClear() {
        if (processedContacts.isEmpty()) return;
        new AlertDialog.Builder(this)
            .setTitle("Clear all contacts?")
            .setMessage("This will remove all " + processedContacts.size() +
                        " contacts from the current session. No device data is affected.")
            .setPositiveButton("Clear", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    processedContacts.clear();
                    removedNames.clear();
                    adapter.notifyDataSetChanged();
                    resultSection.setVisibility(View.GONE);
                    statusText.setText("");
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    // =========================================================================
    // Duplicates review dialog
    // =========================================================================

    /**
     * Shows a scrollable list of removed duplicate names.
     * onContinue is run after the user dismisses.
     */
    private void showDuplicatesDialog(final Runnable onContinue) {
        if (removedNames.isEmpty()) {
            onContinue.run();
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (String name : removedNames) sb.append("  • ").append(name).append('\n');

        // Wrap in a ScrollView so long lists are scrollable
        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        int pad = (int)(16 * getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad, pad, pad);
        tv.setText(sb.toString().trim());
        tv.setTextSize(13f);
        sv.addView(tv);

        new AlertDialog.Builder(this)
            .setTitle(removedNames.size() + " duplicate" +
                      (removedNames.size() == 1 ? "" : "s") + " removed")
            .setView(sv)
            .setPositiveButton("Continue", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) { onContinue.run(); }
            })
            .setNeutralButton("Go Back", null)
            .show();
    }

    // =========================================================================
    // Export VCF
    // =========================================================================

    private void maybeShowDupesBeforeExport() {
        showDuplicatesDialog(new Runnable() {
            @Override public void run() {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.setType("text/vcard");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.putExtra(Intent.EXTRA_TITLE, "contacts_clean.vcf");
                startActivityForResult(i, REQ_VCF_SAVE);
            }
        });
    }

    private void doSaveVcf(final Uri uri) {
        processInBackground(new Runnable() {
            @Override public void run() {
                try {
                    int cc = getCountryCode();
                    OutputStream os = getContentResolver().openOutputStream(uri);
                    boolean ok = new VcfWriter().write(processedContacts, os, cc);
                    os.close();
                    final String msg = ok
                        ? "Saved " + processedContacts.size() + " contacts."
                        : "Export failed.";
                    mainHandler.post(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                        }
                    });
                } catch (Exception e) {
                    showError("Export failed: " + e.getMessage());
                }
            }
        });
    }

    // =========================================================================
    // Import to Device
    // =========================================================================

    private void maybeShowDupesBeforeImportToDevice() {
        showDuplicatesDialog(new Runnable() {
            @Override public void run() { confirmImportToDevice(); }
        });
    }

    private void confirmImportToDevice() {
        new AlertDialog.Builder(this)
            .setTitle("Add to Device Contacts")
            .setMessage("This will add " + processedContacts.size() +
                        " contacts to your device.\n\nExisting contacts will NOT be deleted.")
            .setPositiveButton("Add Contacts", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    requestWriteContactsPermission();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void doImportToDevice() {
        processInBackground(new Runnable() {
            @Override public void run() {
                int cc = getCountryCode();
                int count = new ContactsProvider()
                    .importContacts(MainActivity.this, processedContacts, cc);
                final String msg = "Added " + count + " contacts to device.";
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    // =========================================================================
    // Contact detail dialog
    // =========================================================================

    private void showContactDetail(StandardContact c) {
        StringBuilder sb = new StringBuilder();
        sb.append(c.getDisplayName()).append("\n\n");
        if (!c.phones.isEmpty()) {
            sb.append("Phones:\n");
            for (String[] p : c.phones)
                sb.append("  ").append(p[0]).append("  (").append(p[1]).append(")\n");
        }
        if (!c.emails.isEmpty()) {
            sb.append("\nEmails:\n");
            for (String[] e : c.emails) sb.append("  ").append(e[0]).append("\n");
        }
        if (!c.orgCompany.isEmpty()) {
            sb.append("\n").append(c.orgCompany);
            if (!c.orgTitle.isEmpty()) sb.append(" — ").append(c.orgTitle);
            sb.append("\n");
        }
        if (!c.note.isEmpty()) sb.append("\nNote: ").append(c.note);

        new AlertDialog.Builder(this)
            .setMessage(sb.toString().trim())
            .setPositiveButton("OK", null)
            .show();
    }

    // =========================================================================
    // Device contacts read
    // =========================================================================

    private void readDeviceContacts() {
        processInBackground(new Runnable() {
            @Override public void run() {
                List<StandardContact> raw =
                    new ContactsProvider().readContacts(MainActivity.this);
                mergeAndProcess(raw);
            }
        });
    }

    // =========================================================================
    // Permissions
    // =========================================================================

    private boolean hasPermission(String perm) {
        if (android.os.Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestReadContactsPermission() {
        if (hasPermission(Manifest.permission.READ_CONTACTS)) {
            readDeviceContacts();
        } else {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQ_PERM_READ);
        }
    }

    private void requestWriteContactsPermission() {
        if (hasPermission(Manifest.permission.WRITE_CONTACTS)) {
            doImportToDevice();
        } else {
            requestPermissions(new String[]{Manifest.permission.WRITE_CONTACTS}, REQ_PERM_WRITE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String[] permissions, int[] grantResults) {
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (requestCode == REQ_PERM_READ)  readDeviceContacts();
            if (requestCode == REQ_PERM_WRITE) doImportToDevice();
        } else {
            Toast.makeText(this, "Permission denied.", Toast.LENGTH_SHORT).show();
        }
    }

    // =========================================================================
    // Prefs helpers
    // =========================================================================

    private int getCountryCode() {
        return getSharedPreferences("contactfix", MODE_PRIVATE)
            .getInt("country_code", CountryCodeHelper.CC_NONE);
    }

    private int getDedupeStrictness() {
        return getSharedPreferences("contactfix", MODE_PRIVATE)
            .getInt("dedup_strictness", StandardContact.STRICT_EXACT);
    }
}
