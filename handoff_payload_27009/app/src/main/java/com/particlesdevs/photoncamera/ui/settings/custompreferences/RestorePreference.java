package com.particlesdevs.photoncamera.ui.settings.custompreferences;

import android.content.Context;
import android.util.AttributeSet;
import androidx.preference.ListPreference;
import com.particlesdevs.photoncamera.util.SimpleStorageHelper;

public class RestorePreference extends ListPreference {
    public static final String CHOOSE_FOLDER = ":iris-config-folder:";
    public static final String BROWSE_XML = ":iris-config-browse:";

    public RestorePreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        setPersistent(false);
    }

    @Override protected void onClick() {
            Context context = getContext();
            String[] names = SimpleStorageHelper.listBackupFileNames(context);
            java.util.ArrayList<String> entries = new java.util.ArrayList<>(java.util.Arrays.asList(names));
            java.util.ArrayList<String> values = new java.util.ArrayList<>(entries);
            if (SimpleStorageHelper.needsConfigFolderGrant(context)) {
                entries.add("Allow access to Configs folder"); values.add(CHOOSE_FOLDER);
            }
            entries.add("Browse XML configuration…"); values.add(BROWSE_XML);
            setEntries(entries.toArray(new String[0]));
            setEntryValues(values.toArray(new String[0]));
            setValue(null);
            super.onClick();
    }
}
