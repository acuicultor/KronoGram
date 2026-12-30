package org.telegram.messenger;

import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

import androidx.annotation.RequiresApi;

/**
 * Android Quick Settings Tile that toggles KronoGram Public / Anti-Shoulder-Surfing Mode
 * (hides chat names/avatars/previews, masks notifications, and activates FLAG_SECURE).
 */
@RequiresApi(api = Build.VERSION_CODES.N)
public class KronoPublicModeTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTileState();
    }

    @Override
    public void onClick() {
        super.onClick();
        KronoConfig.loadConfig();
        boolean next = !KronoConfig.publicPrivacyMode;
        if (next) {
            // Enabling Public Mode is always allowed immediately for quick shoulder-surfing protection.
            KronoConfig.setPublicPrivacyMode(true);
            updateTileState();
            return;
        }
        Runnable disableAction = this::disablePublicModeIfAllowed;
        if (isLocked()) {
            unlockAndRun(disableAction);
        } else {
            disableAction.run();
        }
    }

    private void disablePublicModeIfAllowed() {
        KronoConfig.loadConfig();
        boolean privacyLocked = KronoConfig.lockPrivacySettings
                && (KronoConfig.hasHiddenPasscode() || KronoConfig.isBiometricVaultProtectionActive());
        if (privacyLocked) {
            try {
                Toast.makeText(getApplicationContext(), LocaleController.getString(R.string.KronoPublicModeTileUnlockRequired), Toast.LENGTH_LONG).show();
            } catch (Throwable ignore) {
            }
            updateTileState();
            return;
        }
        KronoConfig.setPublicPrivacyMode(false);
        updateTileState();
    }

    private void updateTileState() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        KronoConfig.loadConfig();
        boolean active = KronoConfig.publicPrivacyMode;
        tile.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(LocaleController.getString(R.string.KronoPublicModeTileLabel));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.setSubtitle(LocaleController.getString(active ? R.string.KronoPublicModeStateOn : R.string.KronoPublicModeStateOff));
        }
        tile.updateTile();
    }

    public static void requestTileUpdate(Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return;
        }
        try {
            TileService.requestListeningState(context, new ComponentName(context, KronoPublicModeTileService.class));
        } catch (Throwable ignore) {
        }
    }
}
