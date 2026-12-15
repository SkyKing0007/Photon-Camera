# Photon 27074 — analog ISO rounding validation

Photon 27074: cap automatic C Photo burst ISO and accept bounded physical ISO rounding end to end

Automatic Experiment C Super Res OFF Photo JPEG/HDR only. Cap requested NORMAL/SHORT/LONG ISO at physical analog maximum. Retain immutable actual shutter-time witness for compatible rounding; use actual per-frame sensor data, exact shutter, and existing geometry/motion/noise safeguards. If pre-shutter exposure is materially incompatible with the capped request, start a fresh group; this can lose the original moment in that exceptional case. Existing manual, Night, RAW-only and other paths are intentionally unchanged. No rendering or shader math edits. Actual Android compilation, device results, and image parity pending.
