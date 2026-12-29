package lan.cctv.overlay

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import kotlin.math.ceil
import kotlin.math.min

internal data class OverlaySize(
    val width: Int,
    val height: Int,
)

internal fun overlaySize(
    available: OverlaySize,
    widthPercent: Int,
    heightPercent: Int?,
    columns: Int,
    rows: Int,
): OverlaySize {
    val width = (available.width * widthPercent / MAX_PERCENT).coerceAtLeast(1)
    if (heightPercent != null) {
        return OverlaySize(width, (available.height * heightPercent / MAX_PERCENT).coerceAtLeast(1))
    }
    val height = (width.toLong() * ASPECT_HEIGHT * rows / (ASPECT_WIDTH * columns)).toInt().coerceAtLeast(1)
    return OverlaySize(width, min(height, available.height))
}

internal fun fitVideoSize(
    available: OverlaySize,
    aspect: Float,
): OverlaySize {
    val widthAtFullHeight = (available.height * aspect).toInt().coerceAtLeast(1)
    if (widthAtFullHeight <= available.width) return OverlaySize(widthAtFullHeight, available.height)
    val height = (available.width / aspect).toInt().coerceAtLeast(1)
    return OverlaySize(available.width, height)
}

internal fun coverVideoSize(
    available: OverlaySize,
    aspect: Float,
): OverlaySize {
    val widthAtFullHeight = ceil(available.height * aspect).toInt().coerceAtLeast(1)
    if (widthAtFullHeight >= available.width) return OverlaySize(widthAtFullHeight, available.height)
    val height = ceil(available.width / aspect).toInt().coerceAtLeast(1)
    return OverlaySize(available.width, height)
}

internal enum class OverlayMode { COMPACT, EXPANDED, FULLSCREEN, CAMERA }

internal val OverlayGrid.rows: Int
    get() = (count + columns - 1) / columns

internal data class OverlayWindowState(
    val mode: OverlayMode,
    val position: OverlayPosition,
    val aspect: Float?,
    val interactive: Boolean,
    val hidden: Boolean,
)

internal class OverlayGeometry(
    private val context: Context,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val dpadOnlyDisplay =
        context.packageManager.run {
            hasSystemFeature(PackageManager.FEATURE_LEANBACK) && !hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        }

    fun params(
        config: OverlayConfig,
        grid: OverlayGrid,
        state: OverlayWindowState,
        strip: StripShape? = null,
    ): WindowManager.LayoutParams {
        val mode = if (state.interactive) OverlayMode.FULLSCREEN else state.mode
        val aspect = state.aspect
        val bounds = displaySize()
        val marginDp = if (mode == OverlayMode.FULLSCREEN || strip != null) 0 else WINDOW_MARGIN_DP
        val margin = (marginDp * context.resources.displayMetrics.density).toInt()
        val available =
            OverlaySize(
                (bounds.width - margin * 2).coerceAtLeast(1),
                (bounds.height - margin * 2).coerceAtLeast(1),
            )
        val compactArea = compactArea(available, config.keepBottomClear, bounds.height / 2 - margin)
        val size =
            when (mode) {
                OverlayMode.COMPACT ->
                    compactWindow(config, grid, aspect, strip, compactArea)
                OverlayMode.EXPANDED, OverlayMode.CAMERA ->
                    sizedWindow(available, EXPANDED_WIDTH_PERCENT, null, grid, aspect)
                OverlayMode.FULLSCREEN -> available
            }
        return WindowManager
            .LayoutParams(
                size.width,
                size.height,
                overlayWindowType(),
                windowFlags(mode, state.interactive),
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = cornerGravity(state.position)
                x = margin
                y = margin
                alpha = opacity(config, state)
                val alignToDisplay =
                    mode == OverlayMode.FULLSCREEN ||
                        strip != null ||
                        (mode == OverlayMode.COMPACT && config.keepTextClear)
                if (alignToDisplay && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    fitInsetsTypes = 0
                }
                title = "CCTV Camera Overlay"
            }
    }

    fun cornerArea(
        params: WindowManager.LayoutParams,
        position: OverlayPosition,
    ): ScreenArea {
        val display = displaySize()
        val left =
            when (position) {
                OverlayPosition.TOP_LEFT, OverlayPosition.BOTTOM_LEFT -> params.x
                else -> display.width - params.x - params.width
            }
        val top = if (position.isTopCorner) params.y else display.height - params.y - params.height
        return ScreenArea(left, top, left + params.width, top + params.height)
    }

    fun place(
        params: WindowManager.LayoutParams,
        position: OverlayPosition?,
    ) {
        if (position == null) params.alpha = 0f else params.gravity = cornerGravity(position)
    }

    private fun displaySize(): OverlaySize =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windows.currentWindowMetrics.bounds.let { OverlaySize(it.width(), it.height()) }
        } else {
            context.resources.displayMetrics.let { OverlaySize(it.widthPixels, it.heightPixels) }
        }

    private fun opacity(
        config: OverlayConfig,
        state: OverlayWindowState,
    ): Float {
        val configured = config.opacityPercent.toFloat() / MAX_PERCENT
        return when {
            state.hidden -> 0f
            state.interactive || state.mode == OverlayMode.FULLSCREEN -> 1f
            dpadOnlyDisplay -> configured
            else -> minOf(configured, maximumOpacity())
        }
    }

    private fun windowFlags(
        mode: OverlayMode,
        interactive: Boolean,
    ): Int {
        val inputFlags = if (interactive) 0 else PASSIVE_FLAGS
        return if (mode == OverlayMode.FULLSCREEN) {
            inputFlags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            inputFlags
        }
    }

    private fun compactWindow(
        config: OverlayConfig,
        grid: OverlayGrid,
        aspect: Float?,
        strip: StripShape?,
        area: OverlaySize,
    ): OverlaySize =
        strip?.size(area, config.widthPercent)
            ?: sizedWindow(area, config.widthPercent, config.heightPercent, grid, aspect)

    private fun sizedWindow(
        available: OverlaySize,
        widthPercent: Int,
        heightPercent: Int?,
        grid: OverlayGrid,
        aspect: Float?,
    ): OverlaySize =
        if (aspect != null && grid == OverlayGrid.ONE && heightPercent == null) {
            fitVideoSize(OverlaySize(available.width * widthPercent / MAX_PERCENT, available.height), aspect)
        } else {
            overlaySize(available, widthPercent, heightPercent, grid.columns, grid.rows)
        }

    private fun cornerGravity(position: OverlayPosition): Int =
        when (position) {
            OverlayPosition.TOP_LEFT -> Gravity.TOP or Gravity.LEFT
            OverlayPosition.TOP_RIGHT -> Gravity.TOP or Gravity.RIGHT
            OverlayPosition.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.LEFT
            OverlayPosition.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.RIGHT
        }

    private fun maximumOpacity(): Float =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch
        } else {
            1f
        }

    private companion object {
        const val PASSIVE_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        const val WINDOW_MARGIN_DP = 16
        const val EXPANDED_WIDTH_PERCENT = 72
    }
}

private const val MAX_PERCENT = 100
private const val ASPECT_HEIGHT = 9
private const val ASPECT_WIDTH = 16

internal fun nextOverlayPosition(current: OverlayPosition?): OverlayPosition {
    val positions = OverlayPosition.entries
    val position = current ?: OverlayConfig().position
    return positions[(position.ordinal + 1) % positions.size]
}

private fun compactArea(
    available: OverlaySize,
    keepBottomClear: Boolean,
    topHalfHeight: Int,
): OverlaySize = if (keepBottomClear) available.copy(height = topHalfHeight.coerceAtLeast(1)) else available
