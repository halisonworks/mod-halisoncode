// Issue #485: H starts the installed app (issue #450) with no URL, so it opens its start page without #local_token.
// The relay keeps the token for it a short while: ask once on load, on a relay socket (only the editor's own origin is
// answered), and store it where pxt keeps the token from #local_token, which the simulator reads at Run.

namespace halisoncode.editor {
    const TOKEN_KEY = "halisoncode/local_token";

    export function takeHandoff(): void {
        if (/[#&]local_token=/.test(window.location.hash)) return; // a tab opened with the token has it already
        let ws: WebSocket;
        try {
            ws = new WebSocket(`ws://${window.location.host}/relay`);
        } catch (e) {
            return;
        }
        ws.onopen = () => ws.send(JSON.stringify({ v: 2, t: "handoff" }));
        ws.onmessage = ev => {
            try {
                const msg = JSON.parse(ev.data as string);
                if (msg.t === "handoff" && typeof msg.token === "string") window.localStorage.setItem(TOKEN_KEY, msg.token);
            } catch (e) {
                // not for us
            }
            ws.close();
        };
        ws.onerror = () => { /* no game running: the stored token stays, and Run says the game is not reachable */ };
    }

    takeHandoff();
}
