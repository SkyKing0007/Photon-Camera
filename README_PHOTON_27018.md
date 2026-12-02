# Photon 27018 — Sabre chroma correction
Upload CONTENTS of STAGE_1_UPLOAD_FIRST, STAGE_2_UPLOAD_SECOND, then STAGE_3_UPLOAD_LAST to experimental-clean-photon-rebuild. Retain earlier files; trigger last. No source push or APK supplied.

Exact successful 27017 authority: run 46964639089, commit 5be370beed5a3bd276952efd83b96c15587376a9, artifact 15654335914. See SHA receipts. 27017 tone and gainmap algorithms remain byte-exact; both SDR and HDR are calculated from the same corrected camera-linear source.

Photo-only Sabre guide excludes clipped support and approaches neutral in its WB calculation domain; retains luminance and attenuates edge confidence where valid evidence is weak. Calibrated D50 opponent cleanup after existing adaptive denoise, before the shared linear export and renderer, runs Lab-hue narrow bright-edge defringe then edge-weighted multiscale chroma suppression. Uses the capture's camera-to-ProPhoto matrix, inverse D50 transform and luminance-preserving chroma bounds. Independent adaptation, not a literal upstream port; inspired by RAWR false_color_correction/PostDemosaicProcessor and RawLens cleanup.glsl. No stronger global denoise, no object/hue mask for general FCC. Real colors can be indistinguishable from artifacts in ambiguous patterned inputs; device IQ, latency, memory and real Android GPU not verified. No change to capture, HDR brackets, sharpening, native/vendor, tone/gainmap equations or other modes.

Retain real 27017 change-aware Actions path, targeted historical failure tests, exact latest source receipts and current compiler/assembly gates.
