# Photon Iris 27077

Photo rendering now uses the approved Sky Trial 2 scene brightness and color transition. The shader applies to eligible bright regions throughout the image, including objects outside the sky. The original gain map algorithm runs on the new base.

Only GpuReferenceGainmapProducer.kt and app/version.properties differ from 27076. The other 2,552 files remain identical. Exposure, frame selection, motion checks, fusion, denoising, shadow settings, diagnostics and menu behavior carry forward.

The same Actions workflow reconstructs the app from the pinned 27063 artifact. It verifies the cumulative patch, runs the existing compiler and host checks and assembles one debug APK. The host replay results describe the five daylight scenes. Android compilation and device image quality await the workflow and device run.
