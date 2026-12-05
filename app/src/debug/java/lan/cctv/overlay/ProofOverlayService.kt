package lan.cctv.overlay

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.hardware.input.InputManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.WindowManager

class ProofOverlayService : Service() {
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private var overlay: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        startForeground(NOTIFICATION_ID, notification())
        if (intent?.action == ACTION_HIDE || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        removeOverlay()
        val useSurfaceView = intent?.getBooleanExtra(EXTRA_SURFACE_VIEW, false) ?: false
        val sample = if (useSurfaceView) createSurfaceSample() else createTextureSample()
        try {
            windows.addView(sample, layoutParams())
            overlay = sample
            Log.i(TAG, "event=overlay_attached surfaceView=$useSurfaceView")
        } catch (exception: WindowManager.BadTokenException) {
            Log.w(TAG, "event=overlay_attachment_failed reason=${exception.javaClass.simpleName}")
            stopSelf()
        } catch (exception: SecurityException) {
            Log.w(TAG, "event=overlay_attachment_failed reason=${exception.javaClass.simpleName}")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }

    private fun removeOverlay() {
        overlay?.let {
            windows.removeViewImmediate(it)
            overlay = null
            Log.i(TAG, "event=overlay_removed")
        }
    }

    private fun layoutParams(): WindowManager.LayoutParams =
        WindowManager
            .LayoutParams(
                dp(SAMPLE_WIDTH_DP),
                dp(SAMPLE_HEIGHT_DP),
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.RIGHT
                x = dp(SAMPLE_MARGIN_DP)
                y = dp(SAMPLE_MARGIN_DP)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    alpha = getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch
                }
                title = "CCTV Overlay Proof"
            }

    private fun createTextureSample(): TextureView =
        TextureView(this).apply {
            surfaceTextureListener =
                object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        render()
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        render()
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

                    private fun render() {
                        val canvas = lockCanvas() ?: return
                        try {
                            drawSample(canvas, R.string.texture_sample)
                        } finally {
                            unlockCanvasAndPost(canvas)
                        }
                    }
                }
        }

    private fun createSurfaceSample(): SurfaceView =
        SurfaceView(this).apply {
            holder.addCallback(
                object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) = Unit

                    override fun surfaceChanged(
                        holder: SurfaceHolder,
                        format: Int,
                        width: Int,
                        height: Int,
                    ) {
                        val canvas = holder.lockCanvas() ?: return
                        try {
                            drawSample(canvas, R.string.surface_sample)
                        } finally {
                            holder.unlockCanvasAndPost(canvas)
                        }
                    }

                    override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
                },
            )
        }

    // Keep the static test card coordinates and palette together.
    @Suppress("MagicNumber")
    private fun drawSample(
        canvas: Canvas,
        label: Int,
    ) {
        canvas.drawColor(Color.rgb(18, 36, 43))
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(145, 225, 202)
                textSize = dp(16).toFloat()
            }
        canvas.drawCircle(dp(18).toFloat(), dp(22).toFloat(), dp(4).toFloat(), paint)
        canvas.drawText(getString(label), dp(30).toFloat(), dp(28).toFloat(), paint)
        val middleX = canvas.width / 2f
        val middleY = canvas.height / 2f + dp(12)
        canvas.drawLine(middleX, dp(42).toFloat(), middleX, canvas.height.toFloat(), paint)
        canvas.drawLine(0f, middleY, canvas.width.toFloat(), middleY, paint)
        Log.i(TAG, "event=sample_frame_submitted label=${resources.getResourceEntryName(label)}")
    }

    private fun notification(): Notification {
        val openControls =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, ProofActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val hide =
            PendingIntent.getService(
                this,
                0,
                Intent(this, ProofOverlayService::class.java).setAction(ACTION_HIDE),
                PendingIntent.FLAG_IMMUTABLE,
            )
        return overlayNotificationBuilder(CHANNEL_ID, getString(R.string.notification_channel))
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_description))
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openControls)
            .addAction(Notification.Action.Builder(null, getString(R.string.hide_overlay), hide).build())
            .setOngoing(true)
            .build()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_SURFACE_VIEW = "lan.cctv.overlay.extra.SURFACE_VIEW"
        private const val ACTION_HIDE = "lan.cctv.overlay.action.HIDE"
        private const val CHANNEL_ID = "overlay_test"
        private const val NOTIFICATION_ID = 1
        private const val SAMPLE_WIDTH_DP = 256
        private const val SAMPLE_HEIGHT_DP = 144
        private const val SAMPLE_MARGIN_DP = 24
        private const val TAG = "CctvOverlayProof"
    }
}
