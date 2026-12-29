package lan.cctv.overlay

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

internal class OverlayRemoteActions(
    val onSelection: (Int?) -> Unit,
    val onPage: (Int) -> Unit,
    val onGroup: (String?) -> Unit = {},
    val onReturn: () -> Unit,
    val onSettings: () -> Unit,
)

internal class OverlayRemoteControls(
    context: Context,
    catalog: OverlayCameraPage,
    actions: OverlayRemoteActions,
) : LinearLayout(context) {
    private val preferredFocus: View
    private val cameraPicker =
        LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = GONE
            setBackgroundResource(R.drawable.fullscreen_controls_panel)
        }
    private val camerasButton: Button

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val page = catalog.page
        val row =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(
                    dp(context, FOOTER_PADDING_DP),
                    dp(context, FOOTER_PADDING_DP),
                    dp(context, FOOTER_PADDING_DP),
                    dp(context, FOOTER_PADDING_DP),
                )
            }
        val title =
            if (page.pageCount == 1) {
                context.getString(R.string.fullscreen_grid)
            } else {
                context.getString(R.string.camera_page, page.index + 1, page.pageCount)
            }
        val inGrid = catalog.selectedIndex == null
        val all =
            row
                .remoteButton(title, R.drawable.ic_material_dashboard) {
                    if (!inGrid) actions.onSelection(null)
                }.apply {
                    isSelected = inGrid
                    isEnabled = !isSelected
                    isFocusable = isEnabled
                    isFocusableInTouchMode = isEnabled
                }
        camerasButton =
            row.remoteButton(context.getString(R.string.fullscreen_cameras), R.drawable.ic_material_videocam) {
                if (!closeCameraPicker()) openCameraPicker()
            }
        val previous =
            if (page.hasPrevious) {
                row.remoteButton(
                    context.getString(R.string.previous_camera_page),
                    R.drawable.ic_material_chevron_left,
                ) {
                    actions.onPage(page.index - 1)
                }
            } else {
                null
            }
        val cameraButtons =
            catalog.choices.subList(page.start, page.end).map { (index, camera) ->
                cameraPicker
                    .remoteButton(camera.name, R.drawable.ic_material_videocam) {
                        closeCameraPicker()
                        actions.onSelection(index)
                    }.apply {
                        layoutParams = LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                        isSelected = index == catalog.selectedIndex
                    }
            }
        val next =
            if (page.hasNext) {
                row.remoteButton(
                    context.getString(R.string.next_camera_page),
                    R.drawable.ic_material_chevron_right,
                ) {
                    actions.onPage(page.index + 1)
                }
            } else {
                null
            }
        val group =
            if (catalog.groups.isEmpty()) {
                null
            } else {
                val title = catalog.activeGroup ?: context.getString(R.string.all_camera_groups)
                row.remoteButton(context.getString(R.string.camera_group, title), R.drawable.ic_material_folder) {
                    actions.onGroup(catalog.nextGroup())
                }
            }
        val settings =
            row.remoteButton(
                context.getString(R.string.fullscreen_settings),
                R.drawable.ic_material_settings,
                actions.onSettings,
            )
        val exit =
            row.remoteButton(
                context.getString(R.string.fullscreen_exit),
                R.drawable.ic_material_close,
                actions.onReturn,
            )
        camerasButton.isEnabled = cameraButtons.isNotEmpty()
        camerasButton.isFocusable = camerasButton.isEnabled
        val buttons = listOfNotNull(all, camerasButton, previous, next, group, settings, exit).filter(View::isEnabled)
        buttons.forEachIndexed { index, button ->
            button.nextFocusLeftId = buttons.getOrElse(index - 1) { button }.id
            button.nextFocusRightId = buttons.getOrElse(index + 1) { button }.id
        }
        camerasButton.isSelected = catalog.selectedIndex != null
        camerasButton.setOnKeyListener { _, keyCode, event ->
            if (keyCode != KeyEvent.KEYCODE_DPAD_UP) {
                false
            } else {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) openCameraPicker()
                true
            }
        }
        cameraButtons.forEachIndexed { index, button ->
            button.nextFocusUpId = cameraButtons.getOrElse(index - 1) { button }.id
            button.nextFocusDownId = cameraButtons.getOrElse(index + 1) { camerasButton }.id
        }

        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        addView(cameraPicker, LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        addView(
            HorizontalScrollView(context).apply {
                isFillViewport = true
                isHorizontalScrollBarEnabled = false
                isFocusable = false
                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                setBackgroundResource(R.drawable.fullscreen_controls_panel)
                addView(row)
            },
            LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        preferredFocus = if (camerasButton.isEnabled) camerasButton else buttons.first()
        post(::restoreFocusIfNeeded)
    }

    private fun openCameraPicker() {
        cameraPicker.visibility = VISIBLE
        val selected = (0 until cameraPicker.childCount).map(cameraPicker::getChildAt).firstOrNull(View::isSelected)
        (selected ?: cameraPicker.getChildAt(0))?.requestFocus()
    }

    fun closeCameraPicker(): Boolean {
        if (cameraPicker.visibility != VISIBLE) return false
        cameraPicker.visibility = GONE
        camerasButton.requestFocus()
        return true
    }

    fun restoreFocusIfNeeded() {
        if (visibility == View.VISIBLE && !hasFocus()) preferredFocus.requestFocus()
    }
}

private fun LinearLayout.remoteButton(
    title: String,
    icon: Int,
    action: () -> Unit,
): Button =
    Button(context)
        .apply {
            id = View.generateViewId()
            text = title
            isAllCaps = false
            isFocusable = true
            isFocusableInTouchMode = true
            background = context.getDrawable(R.drawable.fullscreen_control_button)
            setTextColor(context.getColor(R.color.settings_text))
            leadingIcon(icon)
            textSize = BUTTON_TEXT_SP
            minWidth = 0
            minimumWidth = 0
            minHeight = dp(context, BUTTON_HEIGHT_DP)
            stateListAnimator = null
            setPadding(dp(context, BUTTON_PADDING_DP), 0, dp(context, BUTTON_PADDING_DP), 0)
            layoutParams =
                LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                    marginEnd = dp(context, BUTTON_GAP_DP)
                }
            maxWidth = dp(context, MAX_BUTTON_WIDTH_DP)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setOnClickListener { action() }
        }.also(::addView)

private fun dp(
    context: Context,
    value: Int,
): Int = (value * context.resources.displayMetrics.density).toInt()

private const val FOOTER_PADDING_DP = 8
private const val BUTTON_HEIGHT_DP = 44
private const val BUTTON_PADDING_DP = 10
private const val BUTTON_GAP_DP = 6
private const val BUTTON_TEXT_SP = 14f
private const val MAX_BUTTON_WIDTH_DP = 200
