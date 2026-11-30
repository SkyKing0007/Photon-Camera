package com.particlesdevs.photoncamera.ui.settings.custompreferences;
import android.content.Context;
import android.util.AttributeSet;
import com.particlesdevs.photoncamera.settings.PreferenceKeys;
import com.particlesdevs.photoncamera.settings.Iris27008ExternalLensSettings;
/** Inherits the exact horizon switch layout, tints and appearance. */
public final class Iris27008ExternalLensPreference extends ManagedSwitchPreference {
    private boolean rebinding;
    public Iris27008ExternalLensPreference(Context context,AttributeSet attrs){super(context,attrs);}
    @Override public boolean getPersistedBoolean(boolean fallback){return Iris27008ExternalLensSettings.read(getContext(),PreferenceKeys.getCameraID());}
    @Override public boolean persistBoolean(boolean value){return rebinding || Iris27008ExternalLensSettings.write(getContext(),PreferenceKeys.getCameraID(),value);}
    public void refreshForSelectedLens(){rebinding=true;try{setChecked(getPersistedBoolean(false));}finally{rebinding=false;}}
}
