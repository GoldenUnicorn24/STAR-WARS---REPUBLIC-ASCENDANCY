# ChatGPT art handoff, 2026-12-22

Base: claude/v0.8.0-galactic-immersion-premium, 7730a83b34f433b1a036aaec205618f503ec2d82.

Eight new original general portraits: navy female/male 06–07, jedi female/male 03–04.
All are 512×512 and registered in PortraitAssignments; old assigned IDs are preserved.
Four original scene replacements: arrival, bridge, briefing, council, 816×459 native crops.
They retain the existing hero IDs, paths and existing UI call sites. Do not claim 1600×900
native resolution; upgrade only from higher-resolution sources, not fake upscale.
The images were generated with ChatGPT ImageGen, no paid external image API. No likenesses
of known characters intended. The canon portrait permission queue remains separate.
The v0.3 immutable baseline remains unchanged. Manifest and art inventory are synchronized.
The local delta checks verified WebP decode, hashes, byte sizes, dimensions, uniqueness and
the portrait ID set. Full Android build, on-device rendering, and save migration must be
verified in the actual source tree. No signing keys or release build are included.
