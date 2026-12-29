package lan.cctv.overlay

import android.app.Activity
import android.app.AlertDialog
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams

private const val CAMERA_CARD_INSET_DP = 12
private const val CAMERA_CARD_GAP_DP = 6
private const val CAMERA_CARD_VERTICAL_INSET_DP = 2
private const val CAMERA_CARD_ROW_GAP_DP = 4
private const val CAMERA_NAME_SP = 18f

internal class SettingsCameraList(
    private val activity: Activity,
    private var cameras: List<CameraConfig>,
    private val onUpdated: (List<CameraConfig>) -> Boolean,
    private val onSelected: (Int, CameraConfig) -> Unit,
    private val onRescan: () -> Unit,
) {
    val content = settingsColumn(activity)

    init {
        render()
    }

    fun update(changed: List<CameraConfig>) {
        if (onUpdated(changed)) display(changed)
    }

    fun display(changed: List<CameraConfig>) {
        cameras = changed
        render()
    }

    private fun render() {
        content.removeAllViews()
        cameras.forEachIndexed(::addCard)
        content.button(activity.getString(R.string.settings_add_camera)) { addCamera() }.apply {
            setBackgroundResource(R.drawable.settings_primary_action)
            leadingIcon(R.drawable.ic_material_add)
            val gap = (CAMERA_CARD_ROW_GAP_DP * resources.displayMetrics.density).toInt()
            (layoutParams as LayoutParams).topMargin = gap
        }
    }

    private fun addCamera() {
        AlertDialog
            .Builder(activity)
            .setTitle("Add camera")
            .setItems(arrayOf("Rescan recorder", "Add manually")) { _, choice ->
                if (choice == 0) onRescan() else editCamera(null)
            }.setNegativeButton("Cancel", null)
            .show()
    }

    private fun addCard(
        index: Int,
        camera: CameraConfig,
    ) {
        val density = activity.resources.displayMetrics.density
        val inset = (CAMERA_CARD_INSET_DP * density).toInt()
        val gap = (CAMERA_CARD_GAP_DP * density).toInt()
        val verticalInset = (CAMERA_CARD_VERTICAL_INSET_DP * density).toInt()
        val row =
            LinearLayout(activity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.settings_camera_card)
                setPadding(inset, verticalInset, gap, verticalInset)
            }
        row.addView(
            ImageView(activity).apply {
                setImageResource(R.drawable.ic_material_videocam)
                setColorFilter(activity.getColor(R.color.settings_focus))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LayoutParams(inset + gap, inset + gap).apply { marginEnd = gap },
        )
        row.label(camera.name, CAMERA_NAME_SP).apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(activity.getColor(R.color.settings_text))
        }
        val view =
            row.button(activity.getString(R.string.settings_camera_view)) { onSelected(index, camera) }.apply {
                leadingIcon(R.drawable.ic_material_visibility)
                id = View.generateViewId()
                isFocusableInTouchMode = true
                contentDescription = activity.getString(R.string.settings_view_named_camera, camera.name)
                isEnabled = camera.enabled
            }
        val edit =
            row.button(activity.getString(R.string.settings_camera_edit)) { editCamera(index) }.apply {
                leadingIcon(R.drawable.ic_material_mode_edit)
                id = View.generateViewId()
                isFocusableInTouchMode = true
                contentDescription = activity.getString(R.string.settings_edit_named_camera, camera.name)
                (layoutParams as LayoutParams).marginStart = gap
                if (camera.enabled) nextFocusLeftId = view.id
            }
        view.nextFocusRightId = edit.id
        content.addView(
            row,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (CAMERA_CARD_ROW_GAP_DP * density).toInt()
            },
        )
    }

    private fun editCamera(index: Int?) {
        val title = if (index == null) "Add camera" else "Edit camera"
        val existing = index?.let(cameras::get)
        val editor = CameraEditor(activity, existing)
        val group = editor.content.field("Camera group (optional)", existing?.group.orEmpty())
        val enabled = editor.content.option("Enable camera", existing?.enabled ?: true)
        val position = index?.let { editor.content.numberField("Camera position", it + 1) }
        activity.showCameraProfileDialog(
            title,
            editor.content,
            onRemove = index?.let { { update(cameras.toMutableList().apply { removeAt(it) }) } },
        ) {
            val camera =
                editor.read().copy(group = group.text.toString().trim(), enabled = enabled.isChecked).validated()
            val target = position?.number("Camera position")
            val updated =
                if (index == null) {
                    cameras + camera
                } else {
                    require(target != null && target in 1..cameras.size) {
                        "Camera position must be between 1 and ${cameras.size}."
                    }
                    cameras.toMutableList().apply {
                        removeAt(index)
                        add(target - 1, camera)
                    }
                }
            update(updated)
        }
    }
}

internal fun Activity.editCameraProfile(
    title: String,
    existing: CameraConfig?,
    onChange: (CameraConfig?) -> Unit,
) {
    val editor = CameraEditor(this, existing)
    showCameraProfileDialog(title, editor.content, onRemove = existing?.let { { onChange(null) } }) {
        onChange(editor.read())
    }
}

private fun Activity.showCameraProfileDialog(
    title: String,
    fields: LinearLayout,
    onRemove: (() -> Unit)?,
    onApply: () -> Unit,
) {
    val dialog =
        AlertDialog
            .Builder(this)
            .setTitle(title)
            .setView(fields.scrollInDialog())
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply", null)
            .apply {
                if (onRemove != null) setNeutralButton("Remove") { _, _ -> onRemove() }
            }.create()
    dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            try {
                onApply()
                dialog.dismiss()
            } catch (error: IllegalArgumentException) {
                notifyUser(error.message.orEmpty())
            }
        }
    }
    dialog.show()
    dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
}
