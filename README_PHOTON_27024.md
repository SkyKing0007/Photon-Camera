# Photon 27024 — controlled Experiment C OFF Photo trial

Upload stage 1, then active workflow YML (stage 2), then trigger TXT (stage 3), in that order to experimental-clean-photon-rebuild. Do not upload to dev. No APK is included.

27023 successful Actions artifact 15854717105 is the sole runtime authority. Eight modified, two new, 2720 protected files. No native/vendor/DNG writer changes. The same prior real compiler and assemble gates remain mandatory. Local numerical/GPU tests are synthetic; device image quality is not verified.

The normal RBF gather image geometry, normal exposure and capture path are unchanged. Sample the actual gather weights at a 64x48 grid to propagate conservative per-frame covariance; use upper quartile across the full field and shadow subset. Reference noise floor only rises on a supported robust fit. GAIN calibrates each CFA phase independently; if a pedestal is unidentifiable, original sensor metadata must pass matched flat patch consistency. Local signed residuals reject coherent channel bias. Observed chroma noise may raise the modeled variance floor, with correct separable spectrum units. No fixed increase to user strength, no forced merge. Existing SHORT precision transport is unchanged.

Settings > HDRx: Experiment C Processing Dumps (default OFF). Only for C OFF Photo, up to 16MP. Saves full-resolution RGBA16F camera-linear stages before and after denoise and chroma cleanup, with dimensions and orientation in a ZIP in Iris diagnostics. Can substantially slow capture and use storage; turn off for normal photos. Unsupported readback/storage skips diagnostics. Not a RAW burst dump. JPEG metadata records the path if successful.

Test all lenses and compare both with and without auxiliary frames. Cross-device behavior, actual chroma reduction and final HDR rendering are not yet proven.
