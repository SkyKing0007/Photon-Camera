# Photon Iris 27078

Photo uses the approved adaptive replay curve. The selected exposure controls how much of the correction reaches the final image. An RGBA8 guide and a small stratified sample drive the same curve and neighborhood color adjustment. The existing HDR gain shader processes the new base. The guide adds a full-size GPU target, a sample readback and an extra full-frame render. Device timing and memory use remain unmeasured.

The 27077 delta contains two Kotlin files and app/version.properties. No settings, capture decisions, merge logic, Night rendering or native libraries changed. The workflow still reconstructs from the pinned 27063 artifact and builds one debug APK. Android compilation and device performance remain pending.
