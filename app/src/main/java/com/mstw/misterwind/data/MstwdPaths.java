package com.mstw.misterwind.data;

import android.content.Context;

import java.io.File;

public final class MstwdPaths {
    private MstwdPaths() {
    }

    public static File root(Context context) {
        File root = new File(context.getFilesDir(), "mstwd");
        ensure(root);
        return root;
    }

    public static File databaseFile(Context context) {
        return new File(root(context), "mstwd.db");
    }

    public static File checkinImageDir(Context context) {
        File dir = new File(root(context), "checkins/images");
        ensure(dir);
        return dir;
    }

    public static File quickNoteImageDir(Context context) {
        File dir = new File(root(context), "quick-notes/images");
        ensure(dir);
        return dir;
    }

    public static String displayRoot(Context context) {
        return "./mstwd (" + root(context).getAbsolutePath() + ")";
    }

    private static void ensure(File file) {
        if (!file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.mkdirs();
        }
    }
}
