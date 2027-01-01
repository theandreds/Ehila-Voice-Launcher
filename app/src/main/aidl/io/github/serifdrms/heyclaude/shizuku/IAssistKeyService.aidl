// Modified by andreds; see CHANGELOG.md.
package io.github.serifdrms.heyclaude.shizuku;

interface IAssistKeyService {

    // Transaction code Shizuku uses to tear the service down.
    void destroy() = 16777114;

    // Sends KEYCODE_ASSIST, the same event as holding the side key.
    boolean pressAssistKey() = 1;

    // Sends KEYCODE_WAKEUP, which turns the screen on. It does not unlock the phone.
    boolean wakeScreen() = 2;

    // Asks Android to show its unlock prompt. A PIN, fingerprint or face is still required.
    boolean showUnlockPrompt() = 3;

    // Starts this app's own listening service, for use after a reboot.
    boolean startListening() = 4;

    // Puts this app's own tile into the Quick Settings panel, or takes it out.
    boolean setTileShown(boolean shown) = 5;

    // Whether Google Maps has a foreground service running, as it does while navigating. Says nothing else.
    boolean isMapsBusy() = 6;

    // What Google Maps is doing: 0 no navigation, 1 navigating but not by car, 2 by car,
    // 3 navigating somehow, -1 unknown. Only while Maps navigates, this looks for the way of
    // travel in Maps' own status report. That report also describes its screen and position:
    // none of it is passed on, kept or logged.
    int mapsTrip() = 7;
}
