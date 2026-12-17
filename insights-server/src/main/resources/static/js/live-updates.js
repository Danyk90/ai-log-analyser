/*
 * Live dashboard updates over Server-Sent Events.
 *
 * The page opts in with data attributes on <body>:
 *   data-live-url      the stream URL
 *   data-live="list"   reload on any error group change
 *   data-live="detail" reload only when data-fingerprint changes
 * EventSource reconnects on its own when the stream drops; the status badge shows the state.
 */
(function () {
    "use strict";

    var body = document.body;
    var mode = body.dataset.live;
    var url = body.dataset.liveUrl;
    if (!mode || !url || !window.EventSource) {
        return;
    }

    var fingerprint = body.dataset.fingerprint;
    var status = document.getElementById("live-status");
    var reloadTimer = null;
    // Several changes usually arrive together (a new group, then its analysis); reload once for all of them
    var RELOAD_DELAY_MS = 800;

    function showStatus(text, live) {
        if (!status) {
            return;
        }
        status.hidden = false;
        status.textContent = text;
        status.classList.toggle("live-on", live);
    }

    function scheduleReload() {
        if (reloadTimer !== null) {
            return;
        }
        showStatus("Updating…", true);
        reloadTimer = window.setTimeout(function () {
            window.location.reload();
        }, RELOAD_DELAY_MS);
    }

    var source = new EventSource(url);

    source.addEventListener("connected", function () {
        showStatus("Live", true);
    });

    source.addEventListener("error-group", function (event) {
        var update;
        try {
            update = JSON.parse(event.data);
        } catch (e) {
            return;
        }
        if (mode === "detail" && update.fingerprint !== fingerprint) {
            return;
        }
        scheduleReload();
    });

    source.addEventListener("error", function () {
        showStatus(source.readyState === EventSource.CLOSED ? "Offline" : "Reconnecting…", false);
    });

    window.addEventListener("pagehide", function () {
        source.close();
    });
})();
