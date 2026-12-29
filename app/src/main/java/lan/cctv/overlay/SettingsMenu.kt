package lan.cctv.overlay

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

private const val SETTINGS_ICON_GAP_DP = 8
private const val SIDEBAR_DP = 244
private const val PAGE_PADDING_DP = 28
private const val MENU_PADDING_DP = 16
private const val LOGO_DP = 56
private const val BRAND_GAP_DP = 12
private const val TITLE_SP = 32f
private const val NAV_SP = 15f
private const val SECTION_ICON_DP = 26
private const val SUBTITLE_SP = 14f

internal class SettingsMenu(
    private val activity: Activity,
) {
    val root =
        object : LinearLayout(activity) {
            override fun focusSearch(
                focused: View,
                direction: Int,
            ): View? {
                val target = super.focusSearch(focused, direction)
                val row = focused.parent as? LinearLayout
                val staysInRow = row?.orientation == HORIZONTAL && target?.parent === row
                if (direction == View.FOCUS_LEFT && row != rail && !staysInRow) return activeTab
                return target
            }
        }.apply {
            setBackgroundColor(activity.getColor(R.color.settings_menu_surface))
        }
    private val rail =
        settingsColumn(activity).apply {
            setBackgroundColor(activity.getColor(R.color.settings_rail))
            setPadding(dp(MENU_PADDING_DP), dp(MENU_PADDING_DP), dp(MENU_PADDING_DP), dp(MENU_PADDING_DP))
        }
    private val pages =
        ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = false
        }
    private val content = settingsColumn(activity)
    private val sections = mutableListOf<Pair<View, LinearLayout>>()
    private var activeTab: View? = null

    init {
        root.addView(rail, LinearLayout.LayoutParams(dp(SIDEBAR_DP), -1))
        root.addView(pages, LinearLayout.LayoutParams(0, -1, 1f))
        pages.addView(content)
        addBrand()
    }

    private fun addBrand() {
        val brand =
            LinearLayout(activity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(MENU_PADDING_DP))
            }
        val logo =
            ImageView(activity).apply {
                setImageResource(R.mipmap.hikky_icon)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        brand.addView(
            logo,
            LinearLayout.LayoutParams(dp(LOGO_DP), dp(LOGO_DP)).apply { marginEnd = dp(BRAND_GAP_DP) },
        )
        val text = settingsColumn(activity)
        text.label(activity.getString(R.string.app_name), TITLE_SP).apply {
            setTextColor(activity.getColor(R.color.settings_text))
            setTypeface(typeface, Typeface.BOLD)
        }
        text.label(version(), SUBTITLE_SP).setTextColor(activity.getColor(R.color.settings_muted))
        brand.addView(text)
        rail.addView(brand)
    }

    fun section(
        title: Int,
        icon: Int,
    ): LinearLayout {
        val page =
            settingsColumn(activity).apply {
                visibility = View.GONE
                setPadding(dp(PAGE_PADDING_DP), dp(PAGE_PADDING_DP), dp(PAGE_PADDING_DP), dp(PAGE_PADDING_DP))
                label(activity.getString(title), TITLE_SP).apply {
                    setTextColor(activity.getColor(R.color.settings_text))
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(0, 0, 0, dp(MENU_PADDING_DP))
                    headingIcon(icon)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
                }
            }
        val tab =
            rail.button(activity.getString(title)) { select(page) }.apply {
                id = View.generateViewId()
                isAllCaps = false
                isFocusableInTouchMode = true
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                background = activity.getDrawable(R.drawable.settings_nav_item)
                setTextColor(activity.getColor(R.color.settings_text))
                leadingIcon(icon)
                setOnFocusChangeListener { _, focused -> if (focused && !page.isShown) select(page) }
                textSize = NAV_SP
                setPadding(dp(MENU_PADDING_DP), 0, dp(MENU_PADDING_DP), 0)
            }
        sections.add(tab to page)
        content.addView(page)
        return page
    }

    fun selectFirst() {
        selectSection(sections.first().second)
    }

    fun selectSection(page: LinearLayout) {
        select(page)
        activeTab?.requestFocus()
    }

    fun returnToRail(
        event: KeyEvent,
        focused: View?,
    ): Boolean {
        val adjusting = focused is DpadChoice || focused is SeekBar
        if (event.keyCode != KeyEvent.KEYCODE_BACK || !adjusting) return false
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) activeTab?.requestFocus()
        return true
    }

    fun addAbout(page: LinearLayout) {
        val information =
            listOf(
                R.string.settings_version to version(),
                R.string.settings_developer to activity.getString(R.string.hikky_developer),
                R.string.settings_repository to activity.getString(R.string.hikky_repository),
            )
        for ((label, value) in information.filter { it.second.isNotBlank() }) {
            page.label(activity.getString(label), SUBTITLE_SP).apply {
                setTextColor(activity.getColor(R.color.settings_muted))
            }
            page.label(value).apply { setPadding(0, 0, 0, dp(MENU_PADDING_DP)) }
        }
        val privacyTitle = activity.getString(R.string.settings_privacy_policy)
        page.button(privacyTitle) {
            val policy =
                activity.assets
                    .open("privacy-policy.txt")
                    .bufferedReader()
                    .use { it.readText() }
            AlertDialog
                .Builder(activity)
                .setTitle(privacyTitle)
                .setMessage(policy)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }

    private fun select(active: View) {
        for ((tab, page) in sections) {
            val selected = page === active
            if (selected) activeTab = tab
            tab.isSelected = selected
            page.visibility = if (selected) View.VISIBLE else View.GONE
        }
        pages.scrollTo(0, 0)
    }

    private fun TextView.headingIcon(icon: Int) {
        val drawable = context.getDrawable(icon)?.mutate() ?: return
        drawable.setTint(context.getColor(R.color.settings_focus))
        drawable.setBounds(0, 0, dp(SECTION_ICON_DP), dp(SECTION_ICON_DP))
        setCompoundDrawablesRelative(drawable, null, null, null)
        compoundDrawablePadding = dp(BRAND_GAP_DP)
    }

    private fun version(): String {
        @Suppress("DEPRECATION")
        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        return activity.getString(R.string.hikky_version, info.versionName.orEmpty())
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()
}

internal fun Button.leadingIcon(icon: Int) {
    setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
    compoundDrawableTintList = textColors
    compoundDrawablePadding = (SETTINGS_ICON_GAP_DP * resources.displayMetrics.density).toInt()
}

internal fun LinearLayout.advancedSection(title: String): LinearLayout {
    val section = settingsColumn(context)
    section.visibility = View.GONE
    val toggle =
        button(title) {
            section.visibility = if (section.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
    toggle.leadingIcon(R.drawable.ic_material_chevron_right)
    addView(section)
    return section
}
