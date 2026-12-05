package lan.cctv.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

class OverlayBootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED &&
            Settings.canDrawOverlays(context) &&
            CameraConfigStore(context).load().startOnBoot
        ) {
            OverlayService.command(context, Intent.ACTION_BOOT_COMPLETED)
        }
    }
}
