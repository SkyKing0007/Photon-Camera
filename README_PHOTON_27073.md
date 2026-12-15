# Photon 27073 — performance validation

Photon 27073: reuse exact HDR reference products and context-owned shaders; retain lossless diagnostics

27070 image rendering algorithms retained; 27071 lossless export retained; excludes 27072 extra admission scans. Context-owned HDR program cache, per-donor unchanged SHORT reference reuse on recalibration, prewarm retry. Gainmap source unchanged; texture reuse deferred to preserve the inherited gainmap protection. No native JPEG encoder change; no measured device timing or pixel parity claim. Existing checks and real Android build remain mandatory.
