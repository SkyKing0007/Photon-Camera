package com.particlesdevs.photoncamera.ui.settings;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewGroup.MarginLayoutParams;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.PreferenceCategory;
import com.particlesdevs.photoncamera.settings.Iris26856ABSettings;
import com.particlesdevs.photoncamera.settings.Iris26982CSharpenSettings;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;

import com.google.android.material.snackbar.Snackbar;
import com.particlesdevs.photoncamera.R;
import com.particlesdevs.photoncamera.api.CameraMode;
import com.particlesdevs.photoncamera.app.PhotonCamera;
import com.particlesdevs.photoncamera.app.base.BaseActivity;
import com.particlesdevs.photoncamera.pro.SupportedDevice;
import com.particlesdevs.photoncamera.processing.ImagePath;
import com.particlesdevs.photoncamera.processing.processor.IrisMotionSettings;
import com.particlesdevs.photoncamera.processing.processor.IrisNoiseProfileStore;
import com.particlesdevs.photoncamera.settings.BackupRestoreUtil;
import com.particlesdevs.photoncamera.settings.PreferenceKeys;
import com.particlesdevs.photoncamera.settings.SettingsManager;
import com.particlesdevs.photoncamera.settings.TunablePreferenceGenerator;
import com.particlesdevs.photoncamera.ui.settings.custompreferences.ResetPreferences;
import com.particlesdevs.photoncamera.ui.settings.custompreferences.TunablePngPreference;
import com.particlesdevs.photoncamera.ui.settings.custompreferences.UniversalSeekBarPreference;
import com.particlesdevs.photoncamera.ui.settings.custompreferences.Iris26926FallbackSliderPreference;
import com.particlesdevs.photoncamera.util.Log;
import com.particlesdevs.photoncamera.util.SimpleStorageHelper;
import com.particlesdevs.photoncamera.util.log.FragmentLifeCycleMonitor;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;

import static com.particlesdevs.photoncamera.settings.PreferenceKeys.Key.ALL_DEVICES_NAMES_KEY;
import static com.particlesdevs.photoncamera.settings.PreferenceKeys.SCOPE_GLOBAL;

public class SettingsActivity extends BaseActivity implements PreferenceFragmentCompat.OnPreferenceStartScreenCallback {
    public static boolean toRestartApp;
    private static int sCameraMode = -1;
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        getDelegate().setLocalNightMode(PreferenceKeys.getThemeValue());
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        
        // Get camera mode from intent
        sCameraMode = getIntent().getIntExtra("camera_mode", -1);
        
        // Setup window insets to handle navigation bar
        setupWindowInsets();
        
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.settings_container, new SettingsFragment())
                .commit();
        getSupportFragmentManager().registerFragmentLifecycleCallbacks(new FragmentLifeCycleMonitor(), true);

    }
    
    private void setupWindowInsets() {
        View settingsContainer = findViewById(R.id.settings_container);
        if (settingsContainer != null) {
            ViewCompat.setOnApplyWindowInsetsListener(settingsContainer, (v, windowInsets) -> {
                Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
                int navbarBottom = insets.bottom;
                
                // Apply margin bottom if navigation bar is present
                MarginLayoutParams layoutParams = (MarginLayoutParams) v.getLayoutParams();
                if (layoutParams != null) {
                    layoutParams.bottomMargin = navbarBottom;
                    v.setLayoutParams(layoutParams);
                }
                
                // Return consumed insets to prevent default behavior
                return windowInsets;
            });
            
            // Request insets to be applied
            ViewCompat.requestApplyInsets(settingsContainer);
        }
    }

    public void back(View view) {
        onBackPressed();
    }
    @Override
    public boolean onPreferenceStartScreen(@NonNull PreferenceFragmentCompat preferenceFragmentCompat,
                                           PreferenceScreen preferenceScreen) {
        Log.d("SettingsActivity", "onPreferenceStartScreen called for key: " + preferenceScreen.getKey());
        
        // Note: Tunable preferences are already generated in onPreferenceTreeClick before reaching here
        
        FragmentTransaction ft = getSupportFragmentManager().beginTransaction()
                .setCustomAnimations(R.anim.animate_slide_left_enter, R.anim.animate_slide_left_exit
                        , R.anim.animate_card_enter, R.anim.animate_slide_right_exit);
        SettingsFragment fragment = new SettingsFragment();
        Bundle args = new Bundle();
        args.putString(PreferenceFragmentCompat.ARG_PREFERENCE_ROOT, preferenceScreen.getKey());
        fragment.setArguments(args);
        ft.replace(R.id.settings_container, fragment, preferenceScreen.getKey());
        ft.addToBackStack(preferenceScreen.getKey());
        ft.commit();
        return true;
    }

    @Override
    public void onBackPressed() {
        if (toRestartApp) {
            PhotonCamera.restartApp(this);
        }
        super.onBackPressed();
    }

    public static class SettingsFragment extends PreferenceFragmentCompat implements SharedPreferences.OnSharedPreferenceChangeListener, PreferenceManager.OnPreferenceTreeClickListener {
        private static final String KEY_MAIN_PARENT_SCREEN = "prefscreen";
        private Activity activity;
        private SettingsManager mSettingsManager;
        private Context mContext;
        private View mRootView;
        private SupportedDevice supportedDevice;
        private boolean tunablePreferencesGenerated = false;
        private ActivityResultLauncher<String[]> lutImportLauncher;
        private ActivityResultLauncher<String[]> irisNoiseModelImportLauncher;
        private ActivityResultLauncher<Uri> irisConfigFolderLauncher;
        private ActivityResultLauncher<String[]> irisConfigDocumentLauncher;
        private String iris26914ImportLensId;
        private String iris26984BoundSelected;
        private String iris26983BoundPhysical;

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            Iris26982CSharpenSettings.prepareUiAliases(requireContext());
            setPreferencesFromResource(R.xml.preferences, rootKey);
        }

        @Override
        public void onCreate(@Nullable Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            activity = getActivity();
            mContext = getContext();
            mSettingsManager = Objects.requireNonNull(PhotonCamera.getInstance(activity)).getSettingsManager();
            supportedDevice = Objects.requireNonNull(PhotonCamera.getInstance(activity)).getSupportedDevice();
            Objects.requireNonNull(getPreferenceScreen().getSharedPreferences())
                    .registerOnSharedPreferenceChangeListener(this);

            // Register PNG import launcher for TunablePngPreference
            // Uses OpenDocument to show the system file picker instead of gallery
            lutImportLauncher = registerForActivityResult(
                    new ActivityResultContracts.OpenDocument(),
                    uri -> {
                        if (uri != null) {
                            String error = TunablePngPreference.handleImportResult(mContext, uri);
                            if (error != null) {
                                PhotonCamera.showToast("PNG import failed: " + error);
                            } else {
                                PhotonCamera.showToast("PNG imported successfully");
                            }
                            TunablePngPreference.refreshActivePreference();
                        }
                    }
            );
            TunablePngPreference.setImportLauncher(lutImportLauncher);

            irisNoiseModelImportLauncher = registerForActivityResult(
                    new ActivityResultContracts.OpenDocument(),
                    uri -> {
                        if (uri == null) return;
                        final String physicalLens = iris26914ImportLensId;
                        iris26914ImportLensId = null;
                        if (physicalLens == null || physicalLens.isEmpty()) return;
                        // The existing .c loader is the single B physical-lens import owner.
                        // Legacy 26912 B storage remains readable: no re-import or lost profile.
                        IrisNoiseProfileStore.ImportResult result =
                                IrisNoiseProfileStore.importBOffForPhysical(mContext, uri, physicalLens);
                        PhotonCamera.showToast(result.getMessage());
                        refreshIrisNoiseProfileUi();
                    });
            
            irisConfigFolderLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
                if (uri == null) return;
                if (SimpleStorageHelper.grantConfigFolder(requireContext(), uri)) {
                    PhotonCamera.showToast("Configs access granted. Tap Restore to choose a configuration.");
                } else {
                    PhotonCamera.showToast("Select Download/Iris Camera/Configs, or browse an XML file directly.");
                }
            });
            irisConfigDocumentLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                String result = BackupRestoreUtil.restoreDocument(requireContext(), uri);
                if (mRootView != null) Snackbar.make(mRootView, result, Snackbar.LENGTH_LONG).show();
                else PhotonCamera.showToast(result);
            });
            // Check if we're opening the tunable submenu specifically
            String rootKey = getArguments() != null ? getArguments().getString(PreferenceFragmentCompat.ARG_PREFERENCE_ROOT) : null;
            Log.d("SettingsFragment", "onCreate with rootKey: " + rootKey);
            
            if ("pref_tunable_submenu".equals(rootKey)) {
                Log.d("SettingsFragment", "This is the tunable submenu fragment, generating preferences now");
                generateTunablePreferences();
            }
            
            filterPreferencesByMode();
            configureFrameCountPreferenceForMode();
            setupIrisMotionPreferences();
            setupIris26982CSharpening();
            // IRIS_26856_SETTINGS_PERSISTENCE_OWNER: physical camera ID, independent of
            // the legacy per-lens JSON toggle and keyed by the exact Camera2 ID.
            setupIris26856Experiments();
            setupPhotoPrefixPreference();
            showHideHdrxSettings();
            setFramesSummary();
            setVersionDetails();
            setupLoggingPreference();
            setHdrxTitle();
            checkEszdTheme();
            setTelegramPref();
            setGithubPref();
            setBackupPref();
            setRestorePref();
            setSupportedDevices();
            setProTitle();
            setThisDevice();
        }
        
        // IRIS_26857_AB_EXISTING_PER_LENS_SETTINGS_OWNER
        // Do not enumerate Camera2 logical/physical IDs in a second category.
        // The existing HDRX preference title is already "Lens:<active ID>";
        // user selection remains stored under the unchanged 26856 physical
        // lens key and capture freezes the selected value at shutter press.
        private void setupIris26856Experiments() {
            PreferenceGroup lens = findPreference(mContext.getString(R.string.pref_category_hdrx_key));
            if (lens == null || mContext == null) return;
            String active = PreferenceKeys.getCameraID();
            if (active == null || active.trim().isEmpty()) return;
            ListPreference mode = new ListPreference(mContext);
            mode.setKey("iris_26856_mode_" + active);
            mode.setTitle("Reconstruction experiment");
            // Expose C for an explicit controlled device trial after actual 26972
            // Android compilation. The independent C owner has no A/B fallback.
            // This selector remains per-physical-lens and preserves A/B values.
            final boolean iris26972CReady =
                    com.particlesdevs.photoncamera.processing.experimentc.Iris26972CContract.CONTROLLED_DEVICE_TRIAL_ENABLED;
            mode.setEntries(iris26972CReady
                    ? new CharSequence[]{"A", "B", "C"} : new CharSequence[]{"A", "B"});
            mode.setEntryValues(iris26972CReady
                    ? new CharSequence[]{"A", "B", "C"} : new CharSequence[]{"A", "B"});
            mode.setPersistent(false);
            mode.setValue(Iris26856ABSettings.read(mContext, active, active).id);
            mode.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
            mode.setOnPreferenceChangeListener((preference, newValue) -> {
                Iris26856ABSettings.Mode next = Iris26856ABSettings.Mode.parse(String.valueOf(newValue));
                Iris26856ABSettings.write(mContext, active, next);
                if(next==Iris26856ABSettings.Mode.BJZHOU_26972C) toRestartApp=true;
                // C limits NORMAL RAW to 30 on both Motion and Night; A/B Night remains 50.
                configureFrameCountPreferenceForMode();
                setupIris26982CSharpening();
                return true;
            });
            lens.addPreference(mode);
            // IRIS_26941: the three obsolete fallback tuning sliders are no
            // longer shown. Leave the existing ON-native defaults and stored
            // per-lens fallback values unchanged for strict ON protection.
            // IRIS_26922_AUTO_LK: SR ON automatically enables bounded LK.

        }

        /** Resolve legacy physical values without opening or requiring a Camera2 session.
         * Match the existing direct/hidden-physical route policy; no logical fallback
         * is used to import values from an unrelated physical lens. */
        private String iris26984LegacyPhysical(String selected) {
            if (selected == null || selected.trim().isEmpty()) return null;
            final String requestedAtLaunch = activity.getIntent().getStringExtra("iris_26983_settings_requested_id");
            final String physicalAtLaunch = activity.getIntent().getStringExtra("iris_26983_settings_physical_id");
            if (selected.equals(requestedAtLaunch) && physicalAtLaunch != null && !physicalAtLaunch.isEmpty())
                return physicalAtLaunch;
            if (!selected.contains("-")) return selected;
            final String physical = selected.split("-", 2)[1];
            try {
                android.hardware.camera2.CameraManager manager = (android.hardware.camera2.CameraManager)
                        mContext.getSystemService(Context.CAMERA_SERVICE);
                if (manager == null) return null;
                String[] ids = manager.getCameraIdList();
                if (java.util.Arrays.asList(ids).contains(physical)) return physical;
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    for (String logical : ids) {
                        try {
                            if (manager.getCameraCharacteristics(logical).getPhysicalCameraIds().contains(physical))
                                return physical;
                        } catch (Exception ignored) { }
                    }
                }
            } catch (Exception ignored) { }
            return null;
        }

        /** Same selected-lens authority and UniversalSeekBarPreference as Iris Saturation.
         * Physical identity is optional legacy read evidence, never a widget enable gate. */
        private void setupIris26982CSharpening() {
            if (mContext == null || activity == null) return;
            final String selected = PreferenceKeys.getCameraID();
            final boolean haveSelected = selected != null && !selected.trim().isEmpty();
            final String physicalId = iris26984LegacyPhysical(selected);
            final String modeId = physicalId == null || physicalId.isEmpty() ? selected : physicalId;
            final CameraMode cameraMode = CameraMode.valueOf(
                    sCameraMode == -1 ? PreferenceKeys.getCameraModeOrdinal() : sCameraMode);
            final boolean visible = haveSelected
                    && (cameraMode == CameraMode.MOTION || cameraMode == CameraMode.NIGHT)
                    && !PreferenceKeys.isIrisSuperResOn()
                    && Iris26856ABSettings.read(mContext, modeId, selected) == Iris26856ABSettings.Mode.BJZHOU_26972C;
            final com.particlesdevs.photoncamera.ui.settings.custompreferences.Iris27008ExternalLensPreference externalLens = findPreference("pref_iris_27008_external_lens");
            if (externalLens != null) {
                externalLens.refreshForSelectedLens();
                externalLens.setEnabled(haveSelected);
            }
            final com.particlesdevs.photoncamera.ui.settings.custompreferences.Iris26995SuperResDenoisePreference lkrDenoise = findPreference("pref_iris_26995_lkr_denoise");
            if(lkrDenoise!=null){
                lkrDenoise.refreshForSelectedLens();
                lkrDenoise.setVisible(haveSelected && cameraMode==CameraMode.MOTION && Iris26856ABSettings.read(mContext,modeId,selected)==Iris26856ABSettings.Mode.BJZHOU_26972C);
                lkrDenoise.setEnabled(haveSelected);
            }
            final boolean rebind = haveSelected && (!Objects.equals(selected, iris26984BoundSelected)
                    || !Objects.equals(physicalId, iris26983BoundPhysical));
            for (int band=0; band<3; band++) {
                final UniversalSeekBarPreference preference = findPreference(Iris26982CSharpenSettings.uiKey(band));
                if (preference == null) continue;
                if (rebind) {
                    preference.setPreferenceDataStore(Iris26982CSharpenSettings.forSelectedLens(
                            mContext, selected, physicalId, band, () -> preference.setRuntimeMaxValue(2f)));
                    preference.setRuntimeMaxValue(2f);
                }
                preference.setEnabled(haveSelected);
                preference.setSummary(band == 0 ? R.string.iris_c_mgc_band_0_summary
                        : band == 1 ? R.string.iris_c_mgc_band_1_summary : R.string.iris_c_mgc_band_2_summary);
                preference.setVisible(visible);
            }
            final UniversalSeekBarPreference master = findPreference(Iris26982CSharpenSettings.uiKey(Iris26982CSharpenSettings.MASTER));
            if (master != null) {
                if (rebind) {
                    master.setPreferenceDataStore(Iris26982CSharpenSettings.forSelectedLens(mContext, selected, physicalId,
                            Iris26982CSharpenSettings.MASTER, () -> master.setRuntimeMaxValue(1f)));
                    master.setRuntimeMaxValue(1f);
                }
                master.setEnabled(haveSelected);
                master.setVisible(visible && cameraMode == CameraMode.MOTION);
            }
            for (int gain=Iris26982CSharpenSettings.LOW_CONTRAST; gain<=Iris26982CSharpenSettings.HIGH_CONTRAST; gain++) {
                final UniversalSeekBarPreference preference = findPreference(Iris26982CSharpenSettings.uiKey(gain));
                if (preference == null) continue;
                if (rebind) {
                    preference.setPreferenceDataStore(Iris26982CSharpenSettings.forSelectedLens(
                            mContext, selected, physicalId, gain, () -> preference.setRuntimeMaxValue(1f)));
                    preference.setRuntimeMaxValue(1f);
                }
                preference.setEnabled(haveSelected);
                preference.setVisible(visible && cameraMode == CameraMode.MOTION);
            }
            com.particlesdevs.photoncamera.ui.settings.custompreferences.UniversalSeekBarPreference lumaMaster =
                    findPreference(IrisMotionSettings.KEY_LUMA_DENOISE);
            if (lumaMaster != null) lumaMaster.setRuntimeMaxValue(visible && cameraMode == CameraMode.MOTION ? 4f : 2f);
            for (String key : new String[]{"pref_iris_google_ltm_dehaze", "pref_iris_google_ltm_dha", "pref_iris_google_ltm_ratio"}) {
                androidx.preference.Preference ltm = findPreference(key);
                if (ltm != null) ltm.setVisible(visible && cameraMode == CameraMode.MOTION);
            }
            for (String channel : new String[]{"luma", "chroma"}) {
                com.particlesdevs.photoncamera.ui.settings.custompreferences.Iris26998CAdvancedDenoisePreference advanced =
                    findPreference("pref_iris_26998_c_denoise_" + channel);
                if (advanced != null) advanced.bindLens(selected, visible && cameraMode == CameraMode.MOTION);
            }
            iris26984BoundSelected = selected;
            iris26983BoundPhysical = physicalId;
        }

        private void setupPhotoPrefixPreference() {
            EditTextPreference prefix = findPreference(PreferenceKeys.Key.KEY_PHOTO_PREFIX_NAME.mValue);
            if (prefix == null) return;
            prefix.setSummaryProvider(EditTextPreference.SimpleSummaryProvider.getInstance());
            prefix.setOnBindEditTextListener(editText -> {
                editText.setSingleLine(true);
                editText.setSelectAllOnFocus(true);
            });
            prefix.setOnPreferenceChangeListener((preference, newValue) -> {
                String candidate = newValue == null ? "" : newValue.toString();
                if (!ImagePath.isValidPhotoPrefix(candidate)) {
                    PhotonCamera.showToast("Prefix must be 1-64 filename-safe characters");
                    return false;
                }
                return true;
            });
        }

        private void generateTunablePreferences() {
            // Only generate once per fragment instance
            if (tunablePreferencesGenerated) {
                Log.d("SettingsActivity", "Tunable preferences already generated, skipping");
                return;
            }
            tunablePreferencesGenerated = true;
            Log.d("SettingsActivity", "=== generateTunablePreferences called ===");
            Log.d("SettingsActivity", "Context: " + (mContext != null ? "OK" : "NULL"));
            Log.d("SettingsActivity", "PreferenceScreen: " + (getPreferenceScreen() != null ? "OK" : "NULL"));
            
            try {
                // Ensure tunable classes are registered
                com.particlesdevs.photoncamera.settings.TunableSettingsManager.ensureTunableClassesRegistered();
                
                // Register with TunablePreferenceGenerator for UI generation
                for (Class<?> clazz : com.particlesdevs.photoncamera.settings.TunableRegistry.TUNABLE_CLASSES) {
                    TunablePreferenceGenerator.registerTunableClass(clazz);
                }
                
                Log.d("SettingsActivity", "Registered classes, now generating preferences...");
                
                PreferenceScreen screen = getPreferenceScreen();
                Log.d("SettingsActivity", "Target PreferenceScreen: " + screen.getKey() + " (count before: " + screen.getPreferenceCount() + ")");
                
                // Generate preferences and add to screen
                TunablePreferenceGenerator.generatePreferences(mContext, screen);
                
                Log.d("SettingsActivity", "Generated preferences (count after: " + screen.getPreferenceCount() + ")");
                
                // Add reset button for tunable preferences
                addTunableResetButton();
                
                Log.d("SettingsActivity", "=== generateTunablePreferences completed (final count: " + screen.getPreferenceCount() + ") ===");
            } catch (Exception e) {
                Log.e("SettingsActivity", "ERROR in generateTunablePreferences", e);
                e.printStackTrace();
            }
        }
        
        private void addTunableResetButton() {
            try {
                // When we're inside the tunable submenu fragment, getPreferenceScreen() IS the tunable submenu
                androidx.preference.PreferenceScreen tunableSubmenu = getPreferenceScreen();
                
                if (tunableSubmenu != null) {
                    Log.d("SettingsActivity", "Adding reset button to tunable submenu (preferenceCount before: " + tunableSubmenu.getPreferenceCount() + ")");
                    
                    // Create reset button preference
                    androidx.preference.Preference resetButton = new androidx.preference.Preference(mContext);
                    resetButton.setKey("pref_reset_tunable_settings");
                    resetButton.setTitle("Reset All to Defaults");
                    resetButton.setSummary("Reset all tunable parameters to their default values");
                    resetButton.setIcon(android.R.drawable.ic_menu_revert);
                    resetButton.setOrder(9999); // Force to the end
                    
                    resetButton.setOnPreferenceClickListener(preference -> {
                        // Reset all tunable settings
                        com.particlesdevs.photoncamera.settings.TunableSettingsManager.resetAllToDefaults(mContext);
                        
                        // Restart the settings activity to refresh UI
                        if (getActivity() != null) {
                            getActivity().recreate();
                        }
                        
                        com.particlesdevs.photoncamera.app.PhotonCamera.showToast("Tunable settings reset to defaults");
                        return true;
                    });
                    
                    tunableSubmenu.addPreference(resetButton);
                    Log.d("SettingsActivity", "Added reset button (preferenceCount after: " + tunableSubmenu.getPreferenceCount() + ")");
                } else {
                    Log.w("SettingsActivity", "PreferenceScreen is null, cannot add reset button");
                }
            } catch (Exception e) {
                Log.e("SettingsActivity", "Error adding reset button", e);
            }
        }

        private void filterPreferencesByMode() {
            // Get the camera mode from the activity
            if (sCameraMode == -1) {
                // If no mode is passed, get from preferences
                sCameraMode = PreferenceKeys.getCameraModeOrdinal();
            }
            
            CameraMode cameraMode = CameraMode.valueOf(sCameraMode);
            
            // Show/hide categories based on camera mode
            if (cameraMode == CameraMode.SPEKTRA) {
                // IRIS_26681_SPEKTRA_SETTINGS_FIREWALL
                // Spektra image formation is sealed. Keep only behavior-neutral app/UI categories;
                // no Photo/JPG/HDRX/RAW-video/video processing preference is visible or consumed.
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_photo_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_jpg_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_hdrx_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_video_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_rawvideo_key));
            } else if (cameraMode == CameraMode.RAWVIDEO) {
                // Raw video mode: show raw video settings only
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_photo_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_jpg_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_hdrx_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_video_key));
            } else if (cameraMode == CameraMode.VIDEO) {
                // Regular video mode: show video settings, hide raw video settings
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_photo_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_jpg_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_hdrx_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_rawvideo_key));
            } else {
                // Photo modes: hide all video-specific settings
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_video_key));
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_rawvideo_key));
                if (cameraMode == CameraMode.MOTION) {
                    // Stable Motion bypasses these legacy Photon controls; do not present dead or
                    // capture-affecting knobs beside the real Iris/MGC controls.
                    removePreferenceAnywhere(PreferenceKeys.Key.KEY_SHARPNESS_SEEKBAR.mValue);
                    removePreferenceAnywhere(PreferenceKeys.Key.KEY_SATURATION_SEEKBAR.mValue);
                    removePreferenceAnywhere(PreferenceKeys.Key.KEY_CONTRAST_SEEKBAR.mValue);
                    removePreferenceAnywhere(PreferenceKeys.Key.KEY_EXPOCOMPENSATE_SEEKBAR.mValue);
                    removePreferenceAnywhere(PreferenceKeys.Key.KEY_NOISESTR_SEEKBAR.mValue);
                    removePreferenceAnywhere(PreferenceKeys.Key.KEY_MERGE_SEEKBAR.mValue);
                    removePreferenceAnywhere(PreferenceKeys.Key.KEY_SHADOWS_SEEKBAR.mValue);
                    removePreferenceAnywhere(PreferenceKeys.Key.KEY_COMPRESSOR_SEEKBAR.mValue);
                } else {
                    if (cameraMode != CameraMode.NIGHT) {
                        removePreferenceAnywhere(IrisMotionSettings.KEY_CUSTOM_NOISE_MODEL);
                        removePreferenceAnywhere(IrisMotionSettings.KEY_IMPORT_NOISE_MODEL);
                    }
                    removePreferenceAnywhere(IrisMotionSettings.KEY_LUMA_DENOISE);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_CHROMA_DENOISE);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_HDRQ_CHROMA_DENOISE);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_CHROMA_CORRECTION_STRENGTH);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_ADAPTIVE_SNR_CHROMA_DENOISE);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_RESIDUAL_CHROMA_CUSTOM);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_RESIDUAL_CHROMA_LEVEL1);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_RESIDUAL_CHROMA_LEVEL2);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_RESIDUAL_CHROMA_LEVEL3);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_RESIDUAL_CHROMA_LEVEL4);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_RESIDUAL_CHROMA_LEVEL5);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_EXPOSURE_EV);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_SHADOWS);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_CONTRAST);
                    removePreferenceAnywhere(IrisMotionSettings.KEY_LOCAL_LAPLACIAN_TONE);
                }
            }
        }

        private void configureFrameCountPreferenceForMode() {
            UniversalSeekBarPreference framePreference =
                    findPreference(PreferenceKeys.Key.KEY_FRAME_COUNT.mValue);
            if (framePreference == null) return;
            CameraMode cameraMode = CameraMode.valueOf(
                    sCameraMode == -1 ? PreferenceKeys.getCameraModeOrdinal() : sCameraMode);
            final String activeLens = PreferenceKeys.getCameraID();
            final boolean cChosen = mContext != null && activeLens != null
                    && Iris26856ABSettings.read(mContext, activeLens, activeLens)
                        == Iris26856ABSettings.Mode.BJZHOU_26972C;
            final boolean cap30 = cameraMode == CameraMode.MOTION || cChosen;
            framePreference.setRuntimeMaxValue(cap30 ? 30.0f : 50.0f);
            Log.i("SettingsFragment", "IRIS_26556_FRAME_SLIDER_VIEW mode=" + cameraMode
                    + " persisted=" + PreferenceKeys.getFrameCountValue()
                    + " displayMax=" + (cap30 ? 30 : 50));
        }

        private void setupIrisMotionPreferences() {
            CameraMode cameraMode = CameraMode.valueOf(
                    sCameraMode == -1 ? PreferenceKeys.getCameraModeOrdinal() : sCameraMode);
            if (cameraMode != CameraMode.MOTION && cameraMode != CameraMode.NIGHT) return;

            Preference importPref = findPreference(IrisMotionSettings.KEY_IMPORT_NOISE_MODEL);
            if (importPref != null) {
                importPref.setOnPreferenceClickListener(preference -> {
                    iris26914ImportLensId = PreferenceKeys.getCameraID();
                    irisNoiseModelImportLauncher.launch(new String[]{"*/*"});
                    return true;
                });
            }
            Preference custom = findPreference(IrisMotionSettings.KEY_CUSTOM_NOISE_MODEL);
            if (custom instanceof androidx.preference.TwoStatePreference) {
                androidx.preference.TwoStatePreference physicalSwitch =
                        (androidx.preference.TwoStatePreference) custom;
                physicalSwitch.setPersistent(false);
                String selectedLens = PreferenceKeys.getCameraID();
                physicalSwitch.setChecked(selectedLens != null &&
                        IrisNoiseProfileStore.bOffEnabled(mContext, selectedLens));
            }
            if (custom != null) {
                custom.setOnPreferenceChangeListener((preference, newValue) -> {
                    boolean enable = Boolean.TRUE.equals(newValue);
                    String lens = PreferenceKeys.getCameraID();
                    if (lens == null || lens.isEmpty()) return false;
                    if (enable && !IrisNoiseProfileStore.hasValidStoredBOffForPhysical(mContext, lens)) {
                        PhotonCamera.showToast("Import a valid .c noise model for this lens first");
                        iris26914ImportLensId = lens;
                        irisNoiseModelImportLauncher.launch(new String[]{"*/*"});
                        return false;
                    }
                    IrisNoiseProfileStore.setBOffEnabled(mContext, lens, enable);
                    return true;
                });
            }
            refreshIrisNoiseProfileUi();
            /* IRIS_26762_CUSTOM_ADAPTIVE_UI_PRECEDENCE */
            refreshIrisResidualChromaUi();
        }

        private void refreshIrisResidualChromaUi() {
            Preference adaptive = findPreference(IrisMotionSettings.KEY_ADAPTIVE_SNR_CHROMA_DENOISE);
            if (adaptive == null) return;
            boolean custom = mSettingsManager.getBoolean(SettingsManager.SCOPE_GLOBAL,
                    IrisMotionSettings.KEY_RESIDUAL_CHROMA_CUSTOM, false);
            adaptive.setEnabled(!custom);
        }

        private void refreshIrisNoiseProfileUi() {
            Preference importPref = findPreference(IrisMotionSettings.KEY_IMPORT_NOISE_MODEL);
            if (importPref == null) return;
            String currentLens = PreferenceKeys.getCameraID();
            String name = currentLens == null ? "" :
                    IrisNoiseProfileStore.bOffDisplayName(mContext, currentLens);
            Preference selected = findPreference(IrisMotionSettings.KEY_CUSTOM_NOISE_MODEL);
            if (selected instanceof androidx.preference.TwoStatePreference && currentLens != null)
                ((androidx.preference.TwoStatePreference) selected).setChecked(
                        IrisNoiseProfileStore.bOffEnabled(mContext, currentLens));
            String base = mContext.getString(R.string.iris_import_noise_model);
            importPref.setTitle(name == null || name.isEmpty() ? base : base + " — " + name);
            importPref.setSummary(mContext.getString(R.string.iris_import_noise_model_summary));
        }

        private void showHideHdrxSettings() {
            if (PreferenceKeys.isHdrXOn())
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_jpg_key));
            else
                removePreferenceFromScreen(mContext.getString(R.string.pref_category_hdrx_key));
        }

        @NonNull
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
            if (container != null) container.removeAllViews();
            return super.onCreateView(inflater, container, savedInstanceState);
        }

        @Override
        public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
            super.onViewCreated(view, savedInstanceState);
            mRootView = view;
            setupToolbar();
        }

        private void setupToolbar() {
            if (activity != null) {
                Toolbar toolbar = activity.findViewById(R.id.settings_toolbar);
                if (toolbar != null) {
                    CharSequence title = getPreferenceScreen().getTitle();
                    // Default to "Settings" if title is null
                    if (title == null || title.toString().isEmpty()) {
                        title = "Settings";
                    }
                    toolbar.setTitle(title);
                }
            }
        }
        
        @Override
        public void onResume() {
            super.onResume();
            // Update toolbar title when fragment resumes (e.g., after navigating back)
            setupToolbar();
            setupIris26982CSharpening();
        }


        @Override
        public void onDestroy() {
            super.onDestroy();
            getParentFragmentManager().beginTransaction().remove(SettingsFragment.this).commitAllowingStateLoss();
        }

        private void setTelegramPref() {
            activity.runOnUiThread(()-> {
                Preference myPref = findPreference(PreferenceKeys.Key.KEY_TELEGRAM.mValue);
                if (myPref != null)
                    myPref.setOnPreferenceClickListener(preference -> {
                        Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/photon_camera_channel"));
                        startActivity(browserIntent);
                        return true;
                    });
            });
        }

        private void setGithubPref() {
            activity.runOnUiThread(()-> {
            Preference github = findPreference(PreferenceKeys.Key.KEY_CONTRIBUTORS.mValue);
            if (github != null)
                github.setOnPreferenceClickListener(preference -> {
                    Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/eszdman/PhotonCamera"));
                    startActivity(browserIntent);
                    return true;
                });
            });
        }

        private void setRestorePref() {
                activity.runOnUiThread(()-> {
            Preference restorePref = findPreference(mContext.getString(R.string.pref_restore_preferences_key));
            if (restorePref != null) {
                restorePref.setSummary(mContext.getString(R.string.restore_summary_xml));
                restorePref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String selected = newValue.toString();
                    if (com.particlesdevs.photoncamera.ui.settings.custompreferences.RestorePreference.CHOOSE_FOLDER.equals(selected)) {
                        irisConfigFolderLauncher.launch(SimpleStorageHelper.configPickerStart(mContext));
                        return false;
                    }
                    if (com.particlesdevs.photoncamera.ui.settings.custompreferences.RestorePreference.BROWSE_XML.equals(selected)) {
                        // Some file managers use application/octet-stream for manually copied XML.
                        irisConfigDocumentLauncher.launch(new String[]{"*/*"});
                        return false;
                    }
                    String restoreResult = BackupRestoreUtil.restorePreferences(mContext, selected);
                    Snackbar.make(mRootView, restoreResult, Snackbar.LENGTH_LONG).show();
                    return true;
                });
            }
          });
        }

        private void setBackupPref() {
            activity.runOnUiThread(()-> {
                Preference backupPref = findPreference(mContext.getString(R.string.pref_backup_preferences_key));
                if (backupPref != null) {
                    backupPref.setSummary(mContext.getString(R.string.backup_summary_xml));
                    backupPref.setOnPreferenceChangeListener((preference, newValue) -> {
                        String backupResult = BackupRestoreUtil.backupSettings(mContext, newValue.toString());
                        Snackbar.make(mRootView, backupResult, Snackbar.LENGTH_LONG).show();
                        return true;
                    });
                }
           });
        }
        private void setSupportedDevices() {
            activity.runOnUiThread(()-> {
                Preference preference = findPreference(PreferenceKeys.Key.ALL_DEVICES_NAMES_KEY.mValue);
                if (preference != null) {
                    preference.setSummary((mSettingsManager.getStringSet(PreferenceKeys.Key.DEVICES_PREFERENCE_FILE_NAME.mValue,
                            ALL_DEVICES_NAMES_KEY, Collections.singleton(mContext.getString(R.string.list_not_loaded)))
                            .stream().sorted().map(s -> s + "\n").reduce("\n", String::concat)));
                }
           });
        }

        private void setProTitle() {
            activity.runOnUiThread(()-> {
                    Preference preference = findPreference(mContext.getString(R.string.pref_about_key));
                    if (preference != null && supportedDevice.isSupportedDevice()) {
                        preference.setTitle(R.string.device_support);
                    }
            });
        }

        private void setThisDevice() {
            Preference preference = findPreference(mContext.getString(R.string.pref_this_device_key));
            if (preference != null) {
                preference.setSummary(mContext.getString(R.string.this_device, SupportedDevice.THIS_DEVICE));
            }
        }

        private void removePreferenceAnywhere(String preferenceKey) {
            Preference preference = findPreference(preferenceKey);
            PreferenceGroup hdrx = findPreference(mContext.getString(R.string.pref_category_hdrx_key));
            if (preference != null && hdrx != null) hdrx.removePreference(preference);
        }

        private void removePreferenceFromScreen(String preferenceKey) {
            PreferenceScreen parentScreen = findPreference(SettingsFragment.KEY_MAIN_PARENT_SCREEN);
            if (parentScreen != null)
                if (parentScreen.findPreference(preferenceKey) != null) {
                    parentScreen.removePreference(Objects.requireNonNull(parentScreen.findPreference(preferenceKey)));
                }
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
            if (BackupRestoreUtil.isRestoring()) return;
            // Guard against null key (can happen during preference restore)
            if (key == null) {
                return;
            }
            
            Log.d("SettingsFragment", "onSharedPreferenceChanged: key=" + key);
            IrisMotionSettings.normalizePersistedSlider(key);
            if (PreferenceKeys.Key.KEY_IRIS_SUPER_RES.mValue.equals(key)) setupIris26982CSharpening();
            if (IrisMotionSettings.KEY_RESIDUAL_CHROMA_CUSTOM.equals(key)) {
                refreshIrisResidualChromaUi();
            }
            
            if (key.equals(PreferenceKeys.Key.KEY_SAVE_PER_LENS_SETTINGS.mValue)) {
                setHdrxTitle();
                if (PreferenceKeys.isPerLensSettingsOn()) {
                    PreferenceKeys.loadSettingsForCamera(PreferenceKeys.getCameraID());
                    restartActivity();
                }
            }
            if (key.equalsIgnoreCase(PreferenceKeys.Key.KEY_THEME.mValue)) {
                restartActivity();
            }
            if (key.equalsIgnoreCase(PreferenceKeys.Key.KEY_THEME_ACCENT.mValue)) {
                checkEszdTheme();
                restartActivity();
                toRestartApp = true;
            }
            if (key.equalsIgnoreCase(PreferenceKeys.Key.KEY_SHOW_GRADIENT.mValue)) {
                toRestartApp = true;
            }
            if (key.equalsIgnoreCase(PreferenceKeys.Key.KEY_FRAME_COUNT.mValue)) {
                setFramesSummary();
            }
        }

        private void checkEszdTheme() {
            Preference p = findPreference(PreferenceKeys.Key.KEY_SHOW_GRADIENT.mValue);
            if (p != null)
                p.setEnabled(!mSettingsManager.getString(SCOPE_GLOBAL, PreferenceKeys.Key.KEY_THEME_ACCENT).equalsIgnoreCase("eszdman"));
        }

        private void setHdrxTitle() {
            Preference p = findPreference(mContext.getString(R.string.pref_category_hdrx_key));
            if (p != null) {
                if (PreferenceKeys.isPerLensSettingsOn()) {
                    p.setTitle("Lens:" + PreferenceKeys.getCameraID());
                } else {
                    p.setTitle(mContext.getString(R.string.hdrx));
                }
            }
        }

        private void setFramesSummary() {
            Preference frameCountPreference = findPreference(PreferenceKeys.Key.KEY_FRAME_COUNT.mValue);
            if (frameCountPreference != null) {
                if (mSettingsManager.getInteger(PreferenceKeys.SCOPE_GLOBAL, PreferenceKeys.Key.KEY_FRAME_COUNT) == 1) {
                    frameCountPreference.setSummary(mContext.getString(R.string.unprocessed_raw));
                } else {
                    frameCountPreference.setSummary(mContext.getString(R.string.frame_count_summary));
                }
            }
        }

        private void restartActivity() {
            if (getActivity() != null) {
                Intent intent = new Intent(mContext, getActivity().getClass());
                intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(intent,
                        ActivityOptions.makeCustomAnimation(mContext, R.anim.fade_in, R.anim.fade_out).toBundle());
            }
        }

        private void setupLoggingPreference() {
            Preference logging = findPreference(mContext.getString(R.string.pref_enable_logging_key));
            if (logging == null) return;
            logging.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enabled = Boolean.TRUE.equals(newValue);
                if (enabled) {
                    Log.setLogEnabled(true);
                    Log.setLogFolder(mContext.getApplicationContext());
                    Log.i("SettingsFragment", "IRIS_26816_LOGGING_TOGGLE enabled=true");
                } else {
                    Log.i("SettingsFragment", "IRIS_26816_LOGGING_TOGGLE enabled=false");
                    Log.setLogEnabled(false);
                }
                return true;
            });
        }

        private void setVersionDetails() {
            activity.runOnUiThread(() -> {
                Preference about = findPreference(mContext.getString(R.string.pref_version_key));
                if (about != null) {
                    try {
                        PackageInfo packageInfo = mContext.getPackageManager().getPackageInfo(mContext.getPackageName(), 0);
                        String versionName = packageInfo.versionName;
                        long versionCode = packageInfo.versionCode;

                        Date date = new Date(packageInfo.lastUpdateTime);
                        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy HH:mm:ss z", Locale.US);
                        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));

                        about.setSummary(mContext.getString(R.string.version_summary, versionName + "." + versionCode, sdf.format(date)));

                    } catch (PackageManager.NameNotFoundException e) {
                        e.printStackTrace();
                    }

                }
            });

        }

        @Override
        public boolean onPreferenceTreeClick(@NonNull Preference preference) {
            // Log which preference was clicked
            Log.d("SettingsFragment", "onPreferenceTreeClick: " + preference.getKey());
            
            // Handle tunable submenu click manually to ensure proper navigation
            if ("pref_tunable_submenu".equals(preference.getKey())) {
                Log.d("SettingsFragment", "Tunable submenu clicked, navigating...");
                
                // Navigate to the submenu (preferences will be generated in the new fragment's onCreate)
                if (preference instanceof PreferenceScreen) {
                    PreferenceScreen screen = (PreferenceScreen) preference;
                    if (activity instanceof SettingsActivity) {
                        ((SettingsActivity) activity).onPreferenceStartScreen(this, screen);
                        return true;
                    }
                }
            }
            
            // Return false to allow default handling (like opening other subscreens)
            return super.onPreferenceTreeClick(preference);
        }

        @Override
        public void onDisplayPreferenceDialog(@NonNull Preference preference) {
            if (preference instanceof ResetPreferences) {
                DialogFragment dialogFragment = ResetPreferences.Dialog.newInstance(preference);
                dialogFragment.setTargetFragment(this, 0);
                dialogFragment.show(getParentFragmentManager(), null);
            } else {
                super.onDisplayPreferenceDialog(preference);
            }
        }

    }
}
