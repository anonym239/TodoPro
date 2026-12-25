package com.todopro.basic;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Gibt die exportierte JSON-Datei an WhatsApp und andere Apps weiter, nur zum Lesen. */
public class Files extends ContentProvider {
    private static File dir(Context c) { return new File(c.getCacheDir(), "teilen"); }

    static Uri write(Context c, String name, String text) throws IOException {
        File d = dir(c), f = new File(d, new File(name).getName());
        d.mkdirs();
        try (OutputStream o = new FileOutputStream(f)) { o.write(text.getBytes(StandardCharsets.UTF_8)); }
        return new Uri.Builder().scheme("content").authority(c.getPackageName() + ".files").appendPath(f.getName()).build();
    }

    private File file(Uri u) { return new File(dir(getContext()), new File(String.valueOf(u.getLastPathSegment())).getName()); }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return "application/json"; }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{file(u).getName(), file(u).length()});
        return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
