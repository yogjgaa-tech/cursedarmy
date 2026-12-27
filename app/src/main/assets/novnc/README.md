# noVNC assets

The CI workflow downloads the official noVNC v1.6.0 source archive and places its `app/`, `core/`, `vendor/`, `vnc.html`, and `websockify/` content under `app/src/main/assets/novnc/`.

Upstream: https://github.com/novnc/noVNC
Pinned archive: https://github.com/novnc/noVNC/archive/refs/tags/v1.6.0.zip

A browser client also needs a WebSocket-to-TCP bridge (websockify) between the browser and the VNC TCP port. The current starter UI loads the client page; the VM runtime integration and bridge must be configured before a live desktop connection is available.
