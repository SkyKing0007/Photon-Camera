# Photon 27072 — intelligent auxiliary admission (validation)

Two runtime files changed relative to 27071 V2: Sabre stacker and version.properties. All original shader bodies, including the 27069 grey-block correction and LONG ownership, remain unchanged. Existing diagnostic export and rendering code untouched.

- Before donor registration, scan the full hot-pixel-corrected NORMAL reference RAW. SHORT requires a near-clipped physical Bayer phase or noise-uncertain clipping within the established demand domain. LONG retains any potential shadow scope using a conservative maximum calibrated ratio. Unknown evidence retains donors.
- After existing geometry, photometry and role masks, skip donor guide/covariance, native reconstruction and gather only if the complete role mask proves zero support. Keep any positive measured SHORT or censored bound and any positive calibrated LONG support; no arbitrary coverage quota. LONG variance, motion and local noise-benefit conditions already in its role mask stay intact.
- This deliberately does not reject positive-but-small LONG masks or claim that the 532-pixel sample will be eliminated: exact input RAW is missing. The reference SHORT gate changes acceptance, so device/replay validation is required, especially bright point sources and borderline highlights. Additional scans cost GPU time when donors are useful. No speed or IQ parity promise.

Build the same three stages in experimental-clean-photon-rebuild. Preserve folder paths. Upload whole handoff_payload_27072 and 27070_diagnostic_tests directories, then workflow to .github/workflows, then trigger last. Do not upload this package's outer staging directories. No new build verifiers. Original source and compiler gates still mandatory.
