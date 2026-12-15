package com.particlesdevs.photoncamera.util;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.MediaStore;

import androidx.documentfile.provider.DocumentFile;

import com.anggrayudi.storage.file.DocumentFileCompat;
import com.anggrayudi.storage.file.StorageId;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Locale;

/**
 * IRIS_26772_SELECTED_STORAGE_ROOT_OWNER
 *
 * One Iris storage owner sits above two Android-supported backends on Android 11+:
 * an arbitrary persisted SAF tree chosen by the user, or the platform Downloads collection when
 * the user explicitly chooses Download (whose root Android does not grant through ACTION_OPEN_DOCUMENT_TREE).
 * FileManager's historical Photon-named fields are routing aliases only. Normal camera JPG/HEIC and
 * still DNG output remain owned by DCIM/Camera; Raw is reserved for RAW Video.
 */
public final class SimpleStorageHelper {
    private static final String TAG = "SimpleStorageHelper";
    private static final String PREFS = "iris_storage_access";
    private static final String KEY_TREE_URI = "selected_tree_uri";
    private static final String KEY_BACKEND = "storage_backend";
    private static final String BACKEND_SAF = "saf";
    private static final String BACKEND_DOWNLOADS = "downloads";

    public static final String IRIS_CAMERA_DIR_NAME = "Iris Camera";
    public static final String IRIS_TUNING_DIR_NAME = "Tuning";
    public static final String IRIS_SPEKTRA_DIR_NAME = "Spektra";
    public static final String IRIS_RAW_DIR_NAME = "Raw";
    public static final String IRIS_LOGS_DIR_NAME = "Logs";
    public static final String IRIS_CONFIGS_DIR_NAME = "Configs";
    private static final String[] REQUIRED_DIRS = {IRIS_TUNING_DIR_NAME, IRIS_SPEKTRA_DIR_NAME,
            IRIS_RAW_DIR_NAME, IRIS_LOGS_DIR_NAME, IRIS_CONFIGS_DIR_NAME};

    private static Context sContext;

    private SimpleStorageHelper() {}

    public static void init(Context context) {
        sContext = context == null ? null : context.getApplicationContext();
        if (sContext != null && hasStorageAccess(sContext)) updateFileManagerPaths(sContext);
    }

    /** Persist an arbitrary user-selected SAF tree. */
    public static boolean setStorageRoot(Context context, DocumentFile root) {
        if (context == null || root == null || root.getUri() == null || !root.exists() || !root.canWrite()) {
            return false;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TREE_URI, root.getUri().toString())
                .putString(KEY_BACKEND, BACKEND_SAF)
                .apply();
        Log.i(TAG, "IRIS_26772_STORAGE_ROOT_SELECTED backend=saf uri=" + root.getUri());
        return true;
    }

    /** Use Android's supported Downloads collection instead of requesting the blocked Download SAF root. */
    public static boolean setDownloadsRoot(Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_TREE_URI)
                .putString(KEY_BACKEND, BACKEND_DOWNLOADS)
                .apply();
        Log.i(TAG, "IRIS_26772_STORAGE_ROOT_SELECTED backend=downloads");
        return true;
    }

    public static boolean isDownloadsBackend(Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
        return BACKEND_DOWNLOADS.equals(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_BACKEND, ""));
    }

    public static Uri getStorageRootUri(Context context) {
        if (context == null || isDownloadsBackend(context)) return null;
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TREE_URI, null);
        if (raw == null || raw.isEmpty()) return null;
        try {
            return Uri.parse(raw);
        } catch (Throwable t) {
            Log.e(TAG, "getStorageRootUri: " + t.getMessage());
            return null;
        }
    }

    public static DocumentFile getStorageRoot(Context context) {
        Uri uri = getStorageRootUri(context);
        if (uri == null) return null;
        try {
            DocumentFile root = DocumentFile.fromTreeUri(context, uri);
            return root != null && root.exists() && root.canRead() && root.canWrite() ? root : null;
        } catch (Throwable t) {
            Log.e(TAG, "getStorageRoot: " + t.getMessage());
            return null;
        }
    }

    /** Any valid selected tree or the explicit Downloads backend satisfies storage ownership. */
    public static boolean hasStorageAccess(Context context) {
        if (context == null) return false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return true;
        if (isDownloadsBackend(context)) return true;
        if (getStorageRoot(context) == null) return false;
        return getSelectedRootAbsoluteFile(context) != null;
    }

    /** Both backends materialize the same complete directory set; retry missing children independently. */
    public static synchronized boolean ensureIrisStorageHierarchy(Context context) {
        if (context == null) return false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            File base = new File(Environment.getExternalStorageDirectory(), IRIS_CAMERA_DIR_NAME);
            boolean ok = base.isDirectory() || base.mkdirs();
            for (String child : REQUIRED_DIRS) {
                File dir = new File(base, child);
                ok &= dir.isDirectory() || dir.mkdirs();
            }
            if (ok) configureFileManager(base);
            return ok;
        }
        if (isDownloadsBackend(context)) {
            boolean ok = true;
            for (String child : REQUIRED_DIRS) ok &= ensureDownloadsDirectory(context, child);
            if (ok) {
                File physical = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), IRIS_CAMERA_DIR_NAME);
                configureFileManager(physical);
                Log.i(TAG, "IRIS_26772_STORAGE_HIERARCHY_READY backend=downloads root=" + physical);
            }
            return ok;
        }
        DocumentFile selected = getStorageRoot(context);
        if (selected == null) return false;
        File physical = getIrisCameraAbsoluteFile(context);
        if (physical == null) return false;
        DocumentFile iris = findOrCreateDirectory(selected, IRIS_CAMERA_DIR_NAME);
        if (iris == null) return false;
        boolean ok = true;
        for (String child : REQUIRED_DIRS) ok &= findOrCreateDirectory(iris, child) != null;
        if (ok) {
            configureFileManager(physical);
            Log.i(TAG, "IRIS_26772_STORAGE_HIERARCHY_READY backend=saf root=" + physical);
        }
        return ok;
    }

    private static boolean ensureDownloadsDirectory(Context context, String child) {
        // Android MediaStore can sanitize leading-dot names and infer an extension from MIME.
        // Use a normal, MIME-consistent file name; never depend on raw mkdir in scoped storage.
        android.content.SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String markerId = preferences.getString("downloads_marker_id", null);
        if (markerId == null) {
            markerId = java.util.UUID.randomUUID().toString();
            if (!preferences.edit().putString("downloads_marker_id", markerId).commit()) return false;
        }
        final String path = child + "/IrisStorage-" + markerId + ".txt";
        final byte[] marker = new byte[]{'I', 'R', 'I', 'S', '\n'};
        try {
            Uri uri = findDownloadsUri(context, path);
            if (uri == null) {
                uri = getOrCreateDownloadsUri(context, path, "text/plain", false);
                if (uri == null) return false;
                // Write the actual MediaStore row; exact path/name readback is required.
                if (!matchesDownloadsLocation(context, uri, path)) {
                    context.getContentResolver().delete(uri, null, null);
                    return false;
                }
            }
            // This per-install generated name is reserved exclusively for the marker. Repair
            // interrupted writes too, without touching any user config or log file.
            try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) return false;
                out.write(marker);
            }
            Uri verified = findDownloadsUri(context, path);
            if (verified == null || !matchesDownloadsLocation(context, verified, path)) return false;
            try (InputStream in = context.getContentResolver().openInputStream(verified)) {
                if (in == null) return false;
                for (byte value : marker) if (in.read() != (value & 0xff)) return false;
                return in.read() == -1;
            }
        } catch (Exception e) {
            Log.e(TAG, "ensureDownloadsDirectory " + child + ": " + e.getMessage());
            return false;
        }
    }

    private static boolean matchesDownloadsLocation(Context context, Uri uri, String relative) {
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH},
                null, null, null)) {
            return cursor != null && cursor.moveToFirst()
                    && leafName(relative).equals(cursor.getString(0))
                    && downloadsRelativeDirectory(relative).equals(cursor.getString(1));
        }
    }

    private static void configureFileManager(File irisRoot) {
        FileManager.sPHOTON_DIR = irisRoot;
        FileManager.sPHOTON_TUNING_DIR = new File(irisRoot, IRIS_TUNING_DIR_NAME);
        FileManager.sPHOTON_RAW_DIR = new File(irisRoot, IRIS_RAW_DIR_NAME);
        FileManager.sIRIS_SPEKTRA_DIR = new File(irisRoot, IRIS_SPEKTRA_DIR_NAME);
        // sDCIM_CAMERA deliberately remains the real system DCIM/Camera owner.
    }

    public static void updateFileManagerPaths(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            configureFileManager(new File(Environment.getExternalStorageDirectory(), IRIS_CAMERA_DIR_NAME));
            return;
        }
        File iris = getIrisCameraAbsoluteFile(context);
        if (iris != null) configureFileManager(iris);
    }

    public static File getIrisCameraAbsoluteFile(Context context) {
        if (context == null) return null;
        if (isDownloadsBackend(context)) {
            return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    IRIS_CAMERA_DIR_NAME);
        }
        File selected = getSelectedRootAbsoluteFile(context);
        return selected == null ? null : new File(selected, IRIS_CAMERA_DIR_NAME);
    }

    public static String getIrisRelativePath(Context context, String relativeInsideIris) {
        String selected = getSelectedRootRelativePath(context);
        if (selected == null) return null;
        StringBuilder out = new StringBuilder();
        if (!selected.isEmpty()) out.append(trimSlashes(selected)).append('/');
        out.append(IRIS_CAMERA_DIR_NAME);
        String child = trimSlashes(relativeInsideIris);
        if (!child.isEmpty()) out.append('/').append(child);
        return out.toString();
    }

    public static String getIrisMediaStoreLikePattern(String relativeInsideIris) {
        return sContext == null ? null : getIrisMediaStoreLikePattern(sContext, relativeInsideIris);
    }

    public static String getIrisMediaStoreLikePattern(Context context, String relativeInsideIris) {
        String p = getIrisRelativePath(context, relativeInsideIris);
        return p == null ? null : "%" + trimSlashes(p) + "/%";
    }

    private static String getSelectedRootRelativePath(Context context) {
        if (isDownloadsBackend(context)) return Environment.DIRECTORY_DOWNLOADS;
        Uri uri = getStorageRootUri(context);
        if (uri == null) return null;
        try {
            String authority = uri.getAuthority();
            if (authority != null && authority.contains("downloads")) return Environment.DIRECTORY_DOWNLOADS;
            String id = DocumentsContract.getTreeDocumentId(uri);
            if (id == null) return null;
            int colon = id.indexOf(':');
            if (colon >= 0) return trimSlashes(id.substring(colon + 1));
            if ("downloads".equalsIgnoreCase(id)) return Environment.DIRECTORY_DOWNLOADS;
        } catch (Throwable t) {
            Log.e(TAG, "getSelectedRootRelativePath: " + t.getMessage());
        }
        return null;
    }

    private static String getSelectedStorageId(Context context) {
        if (isDownloadsBackend(context)) return StorageId.PRIMARY;
        Uri uri = getStorageRootUri(context);
        if (uri == null) return null;
        try {
            String authority = uri.getAuthority();
            if (authority != null && authority.contains("downloads")) return StorageId.PRIMARY;
            String id = DocumentsContract.getTreeDocumentId(uri);
            if (id == null) return null;
            int colon = id.indexOf(':');
            if (colon >= 0) return id.substring(0, colon);
            if ("downloads".equalsIgnoreCase(id)) return StorageId.PRIMARY;
        } catch (Throwable t) {
            Log.e(TAG, "getSelectedStorageId: " + t.getMessage());
        }
        return null;
    }

    private static File getSelectedRootAbsoluteFile(Context context) {
        String relative = getSelectedRootRelativePath(context);
        String storageId = getSelectedStorageId(context);
        if (relative == null || storageId == null) return null;
        File volumeRoot = StorageId.PRIMARY.equalsIgnoreCase(storageId)
                ? Environment.getExternalStorageDirectory() : new File("/storage", storageId);
        return relative.isEmpty() ? volumeRoot : new File(volumeRoot, relative);
    }

    private static String irisRelativeFromAbsolutePath(Context context, String absolutePath) {
        if (context == null || absolutePath == null) return null;
        File iris = getIrisCameraAbsoluteFile(context);
        if (iris == null) return null;
        String root = iris.getAbsolutePath();
        String target = new File(absolutePath).getAbsolutePath();
        if (target.equals(root)) return "";
        String prefix = root.endsWith(File.separator) ? root : root + File.separator;
        if (!target.startsWith(prefix)) return null;
        return target.substring(prefix.length()).replace(File.separatorChar, '/');
    }

    private static String dcimCameraRelativeFromAbsolutePath(String absolutePath) {
        if (absolutePath == null || FileManager.sDCIM_CAMERA == null) return null;
        String root = FileManager.sDCIM_CAMERA.getAbsolutePath();
        String target = new File(absolutePath).getAbsolutePath();
        String prefix = root.endsWith(File.separator) ? root : root + File.separator;
        if (!target.startsWith(prefix)) return null;
        String rel = target.substring(prefix.length()).replace(File.separatorChar, '/');
        return rel.contains("/") ? null : rel;
    }

    public static DocumentFile getIrisCameraFolder(Context context) {
        if (isDownloadsBackend(context)) return null;
        DocumentFile selected = getStorageRoot(context);
        if (selected == null) return null;
        DocumentFile iris = selected.findFile(IRIS_CAMERA_DIR_NAME);
        return iris != null && iris.isDirectory() ? iris : null;
    }

    private static final String KEY_CONFIG_TREE = "configs_tree_uri";
    private static final String DOWNLOADS_CONFIG_ID = "primary:Download/Iris Camera/Configs";

    /** Grant only the intended Configs subdirectory, never the blocked Download root. */
    public static Uri configPickerStart(Context context) {
        if (!isDownloadsBackend(context)) return null;
        return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", DOWNLOADS_CONFIG_ID);
    }

    private static boolean correctDownloadsConfigTree(Uri uri) {
        try {
            return uri != null && "com.android.externalstorage.documents".equals(uri.getAuthority()) &&
                    DOWNLOADS_CONFIG_ID.equals(DocumentsContract.getTreeDocumentId(uri));
        } catch (RuntimeException invalid) { return false; }
    }

    public static boolean grantConfigFolder(Context context, Uri uri) {
        if (!isDownloadsBackend(context) || !correctDownloadsConfigTree(uri)) return false;
        ContentResolver resolver = context.getContentResolver();
        try {
            resolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION |
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException writeDenied) {
            try { resolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (SecurityException denied) { return false; }
        }
        try {
            DocumentFile directory = DocumentFile.fromTreeUri(context, uri);
            if (directory == null || !directory.isDirectory() || !directory.canRead()) return false;
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_CONFIG_TREE, uri.toString()).commit();
        } catch (RuntimeException denied) { return false; }
    }

    private static DocumentFile grantedConfigFolder(Context context) {
        if (!isDownloadsBackend(context)) return null;
        String value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CONFIG_TREE, null);
        if (value == null) return null;
        try {
            Uri uri = Uri.parse(value);
            if (!correctDownloadsConfigTree(uri)) return null;
            for (android.content.UriPermission permission : context.getContentResolver().getPersistedUriPermissions()) {
                if (permission.isReadPermission() && uri.equals(permission.getUri())) {
                    DocumentFile folder = DocumentFile.fromTreeUri(context, uri);
                    if (folder != null && folder.isDirectory() && folder.canRead()) return folder;
                }
            }
        } catch (RuntimeException denied) { Log.e(TAG, "Configs grant: " + denied.getMessage()); }
        return null;
    }

    public static boolean needsConfigFolderGrant(Context context) {
        return isDownloadsBackend(context) && grantedConfigFolder(context) == null;
    }

    public static String[] listBackupFileNames(Context context) {
        if (context == null) return new String[0];
        if (grantedConfigFolder(context) == null && !ensureIrisStorageHierarchy(context)) return new String[0];
        java.util.Set<String> names = new java.util.TreeSet<>();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            File[] files = new File(FileManager.sPHOTON_DIR, IRIS_CONFIGS_DIR_NAME).listFiles();
            if (files != null) for (File f : files)
                if (f.isFile() && isConfigName(f.getName())) names.add(f.getName());
        } else if (isDownloadsBackend(context)) {
            DocumentFile folder = grantedConfigFolder(context);
            if (folder != null) try {
                for (DocumentFile f : folder.listFiles())
                    if (f.isFile() && isConfigName(f.getName())) names.add(f.getName());
            } catch (RuntimeException denied) { Log.e(TAG, "Configs tree listing: " + denied.getMessage()); }
            Uri collection = downloadsCollection();
            if (collection == null) return names.toArray(new String[0]);
            try (Cursor cursor = context.getContentResolver().query(collection,
                    new String[]{MediaStore.MediaColumns.DISPLAY_NAME},
                    MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                    new String[]{downloadsRelativeDirectory(IRIS_CONFIGS_DIR_NAME + "/x")}, null)) {
                if (cursor != null) while (cursor.moveToNext()) {
                    String name = cursor.getString(0);
                    if (isConfigName(name)) names.add(name);
                }
            } catch (Exception e) { Log.e(TAG, "listBackupFileNames: " + e.getMessage()); }
        } else {
            DocumentFile iris = getIrisCameraFolder(context);
            DocumentFile configs = iris == null ? null : iris.findFile(IRIS_CONFIGS_DIR_NAME);
            if (configs != null && configs.isDirectory()) for (DocumentFile f : configs.listFiles())
                if (f.isFile() && isConfigName(f.getName())) names.add(f.getName());
        }
        ArrayList<String> result = new ArrayList<>(names);
        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result.toArray(new String[0]);
    }

    private static boolean isConfigName(String name) {
        return name != null && name.length() > 4 && name.toLowerCase(Locale.ROOT).endsWith(".xml")
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && !name.startsWith(".");
    }

    private static String configPath(String name) throws IOException {
        if (!isConfigName(name)) throw new IOException("Invalid XML configuration name");
        return IRIS_CONFIGS_DIR_NAME + "/" + name;
    }

    /** New backups never overwrite an existing user configuration. Verify the saved bytes. */
    public static synchronized void saveConfig(Context context, String name, byte[] bytes) throws Exception {
        String path = configPath(name);
        DocumentFile configFolder = grantedConfigFolder(context);
        if (configFolder == null && !ensureIrisStorageHierarchy(context)) throw new IOException("Storage folder unavailable");
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            File file = new File(FileManager.sPHOTON_DIR, path);
            if (!file.createNewFile()) throw new IOException("Configuration already exists");
            try {
                try (OutputStream out = new FileOutputStream(file)) { out.write(bytes); }
                try (InputStream in = new java.io.FileInputStream(file)) { verifyConfigBytes(in, bytes); }
            } catch (Exception e) { file.delete(); throw e; }
            return;
        }
        if (configFolder != null) {
            if (configFolder.findFile(name) != null) throw new IOException("Configuration already exists");
            if (configFolder.canWrite()) {
                DocumentFile created = configFolder.createFile("text/xml", name);
                if (created == null) throw new IOException("Cannot create configuration");
                try {
                    if (!name.equals(created.getName())) throw new IOException("Configuration name was changed");
                    try (OutputStream out = context.getContentResolver().openOutputStream(created.getUri(), "w")) {
                        if (out == null) throw new IOException("Cannot write configuration");
                        out.write(bytes);
                    }
                    try (InputStream in = context.getContentResolver().openInputStream(created.getUri())) { verifyConfigBytes(in, bytes); }
                    return;
                } catch (Exception failure) { created.delete(); throw failure; }
            }
        }
        if (getIrisFileUri(context, path) != null) throw new IOException("Configuration already exists");
        Uri uri = getOrCreateIrisFileUri(context, path, "text/xml", false);
        if (uri == null) throw new IOException("Cannot create configuration");
        try {
            if (isDownloadsBackend(context)) {
                if (!matchesDownloadsLocation(context, uri, path)) throw new IOException("Configuration name already exists or was changed");
            } else {
                DocumentFile iris = getIrisCameraFolder(context);
                DocumentFile configs = iris == null ? null : iris.findFile(IRIS_CONFIGS_DIR_NAME);
                DocumentFile actual = configs == null ? null : configs.findFile(name);
                if (actual == null || !uri.equals(actual.getUri())) throw new IOException("Configuration name already exists or was changed");
            }
            try (OutputStream out = context.getContentResolver().openOutputStream(uri, "w")) {
                if (out == null) throw new IOException("Cannot write configuration");
                out.write(bytes);
            }
            try (InputStream in = context.getContentResolver().openInputStream(uri)) { verifyConfigBytes(in, bytes); }
        } catch (Exception e) {
            try {
                if (isDownloadsBackend(context)) context.getContentResolver().delete(uri, null, null);
                else DocumentsContract.deleteDocument(context.getContentResolver(), uri);
            } catch (Exception cleanup) { Log.e(TAG, "Config cleanup: " + cleanup.getMessage()); }
            throw e;
        }
    }

    private static void verifyConfigBytes(InputStream in, byte[] expected) throws IOException {
        if (in == null) throw new IOException("Cannot read configuration");
        for (byte b : expected) if (in.read() != (b & 0xff)) throw new IOException("Configuration verification failed");
        if (in.read() != -1) throw new IOException("Configuration length mismatch");
    }

    public static InputStream openConfig(Context context, String name) throws Exception {
        String path = configPath(name);
        DocumentFile folder = grantedConfigFolder(context);
        if (folder != null) {
            DocumentFile file = folder.findFile(name);
            if (file != null && file.isFile()) {
                InputStream selected = context.getContentResolver().openInputStream(file.getUri());
                if (selected != null) return selected;
            }
        }
        if (!ensureIrisStorageHierarchy(context)) throw new IOException("Storage folder unavailable");
        InputStream in = Build.VERSION.SDK_INT < Build.VERSION_CODES.R
                ? new java.io.FileInputStream(new File(FileManager.sPHOTON_DIR, path))
                : openIrisInputStream(context, path);
        if (in == null) throw new FileNotFoundException(name);
        return in;
    }

    public static boolean irisFileExists(String relativeInsideIris) {
        return sContext != null && irisFileExists(sContext, relativeInsideIris);
    }

    public static boolean irisFileExists(Context context, String relativeInsideIris) {
        return getIrisFileUri(context, relativeInsideIris) != null;
    }

    public static InputStream openIrisInputStream(String relativeInsideIris) throws Exception {
        return sContext == null ? null : openIrisInputStream(sContext, relativeInsideIris);
    }

    public static InputStream openIrisInputStream(Context context, String relativeInsideIris) throws Exception {
        Uri uri = getIrisFileUri(context, relativeInsideIris);
        return uri == null ? null : context.getContentResolver().openInputStream(uri);
    }

    public static OutputStream openIrisOutputStream(String relativeInsideIris, String mime) throws Exception {
        return sContext == null ? null : openIrisOutputStream(sContext, relativeInsideIris, mime, false);
    }

    public static OutputStream openIrisAppendOutputStream(Context context, String relativeInsideIris, String mime)
            throws Exception {
        return openIrisOutputStream(context, relativeInsideIris, mime, true);
    }

    private static OutputStream openIrisOutputStream(Context context, String relativeInsideIris, String mime,
                                                     boolean append) throws Exception {
        Uri uri = getOrCreateIrisFileUri(context, relativeInsideIris, mime, !append);
        if (uri == null) return null;
        return context.getContentResolver().openOutputStream(uri, append ? "wa" : "w");
    }

    /** URI-level owner used by Spektra and the logger so both SAF and Downloads backends are valid. */
    public static Uri getOrCreateIrisFileUri(Context context, String relativeInsideIris, String mime,
                                             boolean replace) {
        if (context == null) return null;
        if (isDownloadsBackend(context)) {
            return getOrCreateDownloadsUri(context, relativeInsideIris, mime, replace);
        }
        DocumentFile file = resolveIrisDocument(context, relativeInsideIris, true, mime, replace);
        return file == null ? null : file.getUri();
    }

    /** Freeze the provider identity; restart must never follow changed storage preferences. */
    public static String freezeDiagnosticDestination(Context context) {
        if (isDownloadsBackend(context)) return BACKEND_DOWNLOADS;
        Uri tree = getStorageRootUri(context);
        return tree == null ? null : tree.toString();
    }

    private static DocumentFile diagnosticFolder(Context context, String owner, boolean create) throws IOException {
        if (owner == null || BACKEND_DOWNLOADS.equals(owner)) throw new IOException("Invalid diagnostic SAF owner");
        DocumentFile root = DocumentFile.fromTreeUri(context, Uri.parse(owner));
        if (root == null || !root.isDirectory()) throw new IOException("Diagnostic storage grant unavailable");
        DocumentFile iris = root.findFile(IRIS_CAMERA_DIR_NAME);
        if (iris == null || !iris.isDirectory()) throw new IOException("Diagnostic Iris root unavailable");
        DocumentFile dir = create ? findOrCreateDirectory(iris, "diagnostics") : iris.findFile("diagnostics");
        if (dir != null && !dir.isDirectory()) throw new IOException("Invalid diagnostic directory");
        return dir;
    }
    private static void checkDiagnosticName(String relative) throws IOException {
        if (relative == null || !relative.matches("diagnostics/27070-[0-9]+-[0-9a-f-]{36}(\\.incomplete)?\\.zip"))
            throw new IOException("Invalid capture-owned diagnostic filename");
    }
    public static Uri findDiagnosticArchive(Context context, String owner, String relative) throws IOException {
        checkDiagnosticName(relative);
        if (BACKEND_DOWNLOADS.equals(owner)) {
            // Unlike the general helper, a provider error is not evidence of absence.
            Uri collection = downloadsCollection();
            if (collection == null) throw new IOException("Downloads unavailable");
            Uri queryUri = Build.VERSION.SDK_INT >= 30 ? collection : MediaStore.setIncludePending(collection);
            android.os.Bundle args = new android.os.Bundle();
            args.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?");
            args.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, new String[]{leafName(relative), downloadsRelativeDirectory(relative)});
            if (Build.VERSION.SDK_INT >= 30) args.putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE);
            try (Cursor c = context.getContentResolver().query(queryUri,
                    new String[]{MediaStore.MediaColumns._ID},args,null)) {

                if (c == null) throw new IOException("Diagnostic query unavailable");
                if (!c.moveToFirst()) return null;
                Uri row = ContentUris.withAppendedId(collection, c.getLong(0));
                if (c.moveToNext()) throw new IOException("Duplicate diagnostic rows");
                return row;
            }
        }
        DocumentFile dir = diagnosticFolder(context, owner, false);
        if (dir == null) return null;
        DocumentFile result = dir.findFile(leafName(relative));
        if (result != null && !result.isFile()) throw new IOException("Invalid diagnostic target");
        return result == null ? null : result.getUri();
    }
    public static Uri createDiagnosticArchive(Context context, String owner, String partialPath) throws IOException {
        checkDiagnosticName(partialPath);
        if (!partialPath.endsWith(".incomplete.zip") || findDiagnosticArchive(context, owner, partialPath) != null)
            throw new IOException("Diagnostic partial already exists");
        if (BACKEND_DOWNLOADS.equals(owner)) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, leafName(partialPath));
            values.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, downloadsRelativeDirectory(partialPath));
            // Keep the unfinished file hidden from other apps where MediaStore supports it.
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri row = context.getContentResolver().insert(downloadsCollection(), values);
            if (row == null) throw new IOException("Diagnostic row insert failed");
            if (!matchesDownloadsLocation(context,row,partialPath)) {
                context.getContentResolver().delete(row,null,null);
                throw new IOException("Diagnostic partial location mismatch");
            }
            return row;
        }
        DocumentFile dir = diagnosticFolder(context, owner, true);
        if (dir == null) throw new IOException("Diagnostic directory creation failed");
        DocumentFile f = dir.createFile("application/zip", leafName(partialPath));
        if (f == null) throw new IOException("Diagnostic document creation failed");
        if (!leafName(partialPath).equals(f.getName())) { f.delete(); throw new IOException("Diagnostic document name mismatch"); }
        return f.getUri();
    }
    public static Uri publishDiagnosticArchive(Context context, String owner, Uri temporary, String finalPath) throws Exception {
        checkDiagnosticName(finalPath);
        if (findDiagnosticArchive(context, owner, finalPath) != null) throw new IOException("Diagnostic final path already exists");
        if (BACKEND_DOWNLOADS.equals(owner)) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, leafName(finalPath));
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (context.getContentResolver().update(temporary, values, null, null) != 1 || !matchesDownloadsLocation(context,temporary,finalPath))
                throw new IOException("Diagnostic rename failed");
            return temporary;
        }
        Uri renamed = DocumentsContract.renameDocument(context.getContentResolver(), temporary, leafName(finalPath));
        if (renamed == null) throw new IOException("Diagnostic rename failed");
        Uri finalUri = findDiagnosticArchive(context,owner,finalPath);
        if (finalUri == null || !finalUri.equals(renamed)) throw new IOException("Diagnostic final location mismatch");
        return renamed;
    }

    private static Uri getIrisFileUri(Context context, String relativeInsideIris) {
        if (context == null) return null;
        if (isDownloadsBackend(context)) return findDownloadsUri(context, relativeInsideIris);
        DocumentFile file = resolveIrisDocument(context, relativeInsideIris, false, null, false);
        return file == null || file.isDirectory() ? null : file.getUri();
    }

    /** SAF-only compatibility API retained for old callers; new code should use URI/stream APIs above. */
    public static DocumentFile createOrReplaceIrisFile(Context context, String relativeInsideIris, String mime) {
        if (isDownloadsBackend(context)) return null;
        return resolveIrisDocument(context, relativeInsideIris, true, mime, true);
    }

    private static DocumentFile resolveIrisDocument(Context context, String relativeInsideIris,
                                                     boolean createParents, String mime, boolean replaceFile) {
        if (context == null || isDownloadsBackend(context)) return null;
        DocumentFile iris = getIrisCameraFolder(context);
        if (iris == null) return null;
        String clean = trimSlashes(relativeInsideIris);
        if (clean.isEmpty()) return iris;
        String[] parts = clean.split("/");
        DocumentFile current = iris;
        for (int i = 0; i < parts.length - 1; i++) {
            if (parts[i].isEmpty()) continue;
            DocumentFile next = current.findFile(parts[i]);
            if (next == null && createParents) next = current.createDirectory(parts[i]);
            if (next == null || !next.isDirectory()) return null;
            current = next;
        }
        String leaf = parts[parts.length - 1];
        DocumentFile existing = current.findFile(leaf);
        if (mime == null) return existing;
        if (existing != null && replaceFile && !existing.delete()) return null;
        if (existing != null && !replaceFile) return existing;
        return current.createFile(mime, leaf);
    }

    private static DocumentFile findOrCreateDirectory(DocumentFile parent, String name) {
        DocumentFile existing = parent.findFile(name);
        if (existing != null) return existing.isDirectory() ? existing : null;
        return parent.createDirectory(name);
    }

    private static String trimSlashes(String value) {
        if (value == null) return "";
        return value.replaceAll("^/+|/+$", "");
    }

    private static Uri downloadsCollection() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) : null;
    }

    private static String downloadsRelativeDirectory(String relativeInsideIris) {
        String clean = trimSlashes(relativeInsideIris);
        int slash = clean.lastIndexOf('/');
        String folder = slash >= 0 ? clean.substring(0, slash) : "";
        StringBuilder out = new StringBuilder(Environment.DIRECTORY_DOWNLOADS)
                .append('/').append(IRIS_CAMERA_DIR_NAME).append('/');
        if (!folder.isEmpty()) out.append(folder).append('/');
        return out.toString();
    }

    private static String leafName(String relativeInsideIris) {
        String clean = trimSlashes(relativeInsideIris);
        int slash = clean.lastIndexOf('/');
        return slash >= 0 ? clean.substring(slash + 1) : clean;
    }

    private static Uri findDownloadsUri(Context context, String relativeInsideIris) {
        Uri collection = downloadsCollection();
        String leaf = leafName(relativeInsideIris);
        if (collection == null || leaf.isEmpty()) return null;
        String[] projection = {MediaStore.MediaColumns._ID};
        String selection = MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                + MediaStore.MediaColumns.RELATIVE_PATH + "=?";
        String[] args = {leaf, downloadsRelativeDirectory(relativeInsideIris)};
        try (Cursor cursor = context.getContentResolver().query(collection, projection, selection, args, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return ContentUris.withAppendedId(collection, cursor.getLong(0));
            }
        } catch (Throwable t) {
            Log.e(TAG, "findDownloadsUri: " + t.getMessage());
        }
        return null;
    }

    private static Uri getOrCreateDownloadsUri(Context context, String relativeInsideIris, String mime,
                                               boolean replace) {
        Uri existing = findDownloadsUri(context, relativeInsideIris);
        if (existing != null && !replace) return existing;
        if (existing != null) {
            try { context.getContentResolver().delete(existing, null, null); }
            catch (Throwable t) { Log.e(TAG, "delete Downloads replacement: " + t.getMessage()); return null; }
        }
        Uri collection = downloadsCollection();
        String leaf = leafName(relativeInsideIris);
        if (collection == null || leaf.isEmpty()) return null;
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, leaf);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime == null ? guessMime(leaf) : mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, downloadsRelativeDirectory(relativeInsideIris));
        try {
            return context.getContentResolver().insert(collection, values);
        } catch (Throwable t) {
            Log.e(TAG, "getOrCreateDownloadsUri: " + t.getMessage());
            return null;
        }
    }

    /** Delete old Iris normal/MotionTrace log files without changing logger threading or formatting. */
    public static void cleanupIrisLogFiles(Context context, long cutoffMillis) {
        if (context == null) return;
        if (isDownloadsBackend(context)) {
            Uri collection = downloadsCollection();
            if (collection == null) return;
            String[] projection = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.DATE_MODIFIED};
            String selection = MediaStore.MediaColumns.RELATIVE_PATH + "=?";
            String[] args = {downloadsRelativeDirectory(IRIS_LOGS_DIR_NAME + "/x")};
            try (Cursor cursor = context.getContentResolver().query(collection, projection, selection, args, null)) {
                if (cursor == null) return;
                while (cursor.moveToNext()) {
                    String name = cursor.getString(1);
                    long modified = cursor.getLong(2) * 1000L;
                    if (isIrisLogName(name) && modified > 0 && modified < cutoffMillis) {
                        context.getContentResolver().delete(
                                ContentUris.withAppendedId(collection, cursor.getLong(0)), null, null);
                    }
                }
            } catch (Throwable t) {
                Log.e(TAG, "cleanupIrisLogFiles downloads: " + t.getMessage());
            }
            return;
        }
        DocumentFile logs = resolveIrisDocument(context, IRIS_LOGS_DIR_NAME, false, null, false);
        if (logs == null || !logs.isDirectory()) return;
        for (DocumentFile file : logs.listFiles()) {
            if (file == null || file.isDirectory()) continue;
            if (isIrisLogName(file.getName()) && file.lastModified() > 0 && file.lastModified() < cutoffMillis) {
                file.delete();
            }
        }
    }

    private static boolean isIrisLogName(String name) {
        return name != null && ((name.startsWith("log-") && name.endsWith(".txt"))
                || (name.startsWith("motion-trace-") && name.endsWith(".txt")));
    }

    /** Generic compatibility helper for callers that already hold a primary-storage relative path. */
    public static boolean fileExistsByPath(Context context, String relativePath) {
        try {
            DocumentFile file = DocumentFileCompat.INSTANCE.fromSimplePath(context, StorageId.PRIMARY, relativePath);
            return file != null && file.exists();
        } catch (Throwable t) {
            Log.e(TAG, "fileExistsByPath: " + t.getMessage());
            return false;
        }
    }

    public static InputStream openInputStreamByPath(Context context, String relativePath) throws Exception {
        DocumentFile file = DocumentFileCompat.INSTANCE.fromSimplePath(context, StorageId.PRIMARY, relativePath);
        if (file == null || !file.exists()) throw new FileNotFoundException("File not found: " + relativePath);
        InputStream is = context.getContentResolver().openInputStream(file.getUri());
        if (is == null) throw new IOException("Failed to open stream for: " + relativePath);
        return is;
    }

    public static int openFdForWrite(String absolutePath) {
        if (sContext == null || absolutePath == null) return -1;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            try {
                File target = new File(absolutePath);
                File parent = target.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) return -1;
                ParcelFileDescriptor pfd = ParcelFileDescriptor.open(target,
                        ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE
                                | ParcelFileDescriptor.MODE_READ_WRITE);
                return pfd.detachFd();
            } catch (Exception e) {
                Log.e(TAG, "openFdForWrite legacy: " + e.getMessage());
                return -1;
            }
        }
        try {
            Uri uri = createOrReplaceUriForAbsolutePath(absolutePath);
            if (uri == null) return -1;
            ParcelFileDescriptor pfd = sContext.getContentResolver().openFileDescriptor(uri, "rw");
            return pfd == null ? -1 : pfd.detachFd();
        } catch (Exception e) {
            Log.e(TAG, "openFdForWrite: " + e.getMessage());
            return -1;
        }
    }

    public static OutputStream openOutputStreamByAbsPath(String absolutePath) {
        if (sContext == null || absolutePath == null) return null;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            try {
                File target = new File(absolutePath);
                File parent = target.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) return null;
                return new FileOutputStream(target, false);
            } catch (Exception e) {
                Log.e(TAG, "openOutputStreamByAbsPath legacy: " + e.getMessage());
                return null;
            }
        }
        try {
            Uri uri = createOrReplaceUriForAbsolutePath(absolutePath);
            return uri == null ? null : sContext.getContentResolver().openOutputStream(uri, "w");
        } catch (Exception e) {
            Log.e(TAG, "openOutputStreamByAbsPath: " + e.getMessage());
            return null;
        }
    }

    public static boolean deleteByAbsPath(String absolutePath) {
        if (sContext == null || absolutePath == null) return false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            File f = new File(absolutePath);
            return !f.exists() || f.delete();
        }
        Uri uri = findUriForAbsolutePath(absolutePath);
        if (uri == null) return true;
        try { return sContext.getContentResolver().delete(uri, null, null) >= 0; }
        catch (Throwable t) { Log.e(TAG, "deleteByAbsPath: " + t.getMessage()); return false; }
    }

    public static long lengthByAbsPath(String absolutePath) {
        if (sContext == null || absolutePath == null) return -1L;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return new File(absolutePath).length();
        Uri uri = findUriForAbsolutePath(absolutePath);
        if (uri == null) return -1L;
        try (ParcelFileDescriptor pfd = sContext.getContentResolver().openFileDescriptor(uri, "r")) {
            return pfd == null ? -1L : pfd.getStatSize();
        } catch (Exception e) {
            Log.e(TAG, "lengthByAbsPath: " + e.getMessage());
            return -1L;
        }
    }

    private static Uri createOrReplaceUriForAbsolutePath(String absolutePath) {
        String dcimLeaf = dcimCameraRelativeFromAbsolutePath(absolutePath);
        if (dcimLeaf != null) return getOrCreateDcimCameraUri(sContext, dcimLeaf, true);
        String relative = irisRelativeFromAbsolutePath(sContext, absolutePath);
        if (relative == null || relative.isEmpty()) {
            Log.e(TAG, "target outside Iris/DCIM owners: " + absolutePath);
            return null;
        }
        return getOrCreateIrisFileUri(sContext, relative, guessMime(new File(absolutePath).getName()), true);
    }

    private static Uri findUriForAbsolutePath(String absolutePath) {
        String dcimLeaf = dcimCameraRelativeFromAbsolutePath(absolutePath);
        if (dcimLeaf != null) return findDcimCameraUri(sContext, dcimLeaf);
        String relative = irisRelativeFromAbsolutePath(sContext, absolutePath);
        return relative == null || relative.isEmpty() ? null : getIrisFileUri(sContext, relative);
    }

    private static Uri dcimImagesCollection() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) : null;
    }

    private static Uri findDcimCameraUri(Context context, String displayName) {
        Uri collection = dcimImagesCollection();
        if (context == null || collection == null || displayName == null) return null;
        String[] projection = {MediaStore.MediaColumns._ID};
        String relative = Environment.DIRECTORY_DCIM + "/Camera/";
        String selection = MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                + MediaStore.MediaColumns.RELATIVE_PATH + "=?";
        try (Cursor cursor = context.getContentResolver().query(collection, projection, selection,
                new String[]{displayName, relative}, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return ContentUris.withAppendedId(collection, cursor.getLong(0));
            }
        } catch (Throwable t) {
            Log.e(TAG, "findDcimCameraUri: " + t.getMessage());
        }
        return null;
    }

    private static Uri getOrCreateDcimCameraUri(Context context, String displayName, boolean replace) {
        Uri existing = findDcimCameraUri(context, displayName);
        if (existing != null && !replace) return existing;
        if (existing != null) {
            try { context.getContentResolver().delete(existing, null, null); }
            catch (Throwable t) { Log.e(TAG, "delete DCIM replacement: " + t.getMessage()); return null; }
        }
        Uri collection = dcimImagesCollection();
        if (context == null || collection == null) return null;
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "image/x-adobe-dng");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/Camera/");
        try { return context.getContentResolver().insert(collection, values); }
        catch (Throwable t) { Log.e(TAG, "getOrCreateDcimCameraUri: " + t.getMessage()); return null; }
    }

    private static String guessMime(String fileName) {
        String lower = fileName.toLowerCase(Locale.US);
        if (lower.endsWith(".flac")) return "audio/flac";
        if (lower.endsWith(".csv") || lower.endsWith(".gcsv")) return "text/csv";
        if (lower.endsWith(".txt") || lower.endsWith(".ini")) return "text/plain";
        if (lower.endsWith(".json")) return "application/json";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".dng")) return "image/x-adobe-dng";
        if (lower.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }
}
