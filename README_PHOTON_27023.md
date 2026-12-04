# Photon 27023 — controlled Experiment C OFF Photo trial

Upload stage 1, stage 2, then stage 3 in order to experimental-clean-photon-rebuild. The trigger must be last. Do not upload to dev. This is not a production approval or device IQ proof. No new APK is included.

27022 successful Actions artifact 15812301293 is the sole runtime authority. All mandatory historical/actual compiler checks retained. Runtime edits 8 modified, 2 added, 2718 protected. No native/vendor/DNG writer changes.

Shadow correction uses matched same-CFA flat-patch per-frame calibration (not a spatially varying pedestal). All four channels must qualify; otherwise discard the optional GAIN frame, never fabricate calibration. Empirical read fit falls back to validated per-frame Camera2 read term if unidentifiable. Existing NORMAL reconstruction and observed merged-noise denoiser remain. SHORT uses reciprocal exposure-normalized alignment and local witnesses; admission is not fusion. Late blend preserves NORMAL+GAIN denoise precision, then explicitly encodes/decodes capture-private half float bits for JPEG/profile sampling; no packed DNG export.

Local isolated numerical and GPU tests are synthetic, not physical Android validation. Actual pinned GLSL/SPIR-V, Android Kotlin/Java, NDK, assembly and artifact publication run in Actions. Device test all lenses, shadow blotching, highlight seams, HDRNet exposure and capture latency.
