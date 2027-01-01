package com.example.kasir

import androidx.annotation.StringRes
import com.example.R

enum class KasirShortcut(
    @param:StringRes val labelRes: Int,
    val path: String,
    val url: String,
    val testTag: String
) {
    KASIR(
        labelRes = R.string.shortcut_kasir,
        path = "/kasir",
        url = "${KasirConfig.BASE_URL}/kasir",
        testTag = "shortcut_kasir"
    ),
    DAPUR(
        labelRes = R.string.shortcut_dapur,
        path = "/dapur",
        url = "${KasirConfig.BASE_URL}/dapur",
        testTag = "shortcut_dapur"
    ),
    MENU(
        labelRes = R.string.shortcut_menu,
        path = "/menu",
        url = "${KasirConfig.BASE_URL}/menu",
        testTag = "shortcut_menu"
    );

    companion object {
        fun fromUrl(url: String): KasirShortcut? {
            val lower = url.lowercase()
            return entries.firstOrNull { lower.contains(it.path) }
        }
    }
}

object KasirConfig {
    const val BASE_URL =
        "https://dobakmiejudes-com-juara-pedes-bakmie-judes-897064305836.asia-east1.run.app"
    const val KASIR_URL = "$BASE_URL/kasir"
    const val ALLOWED_HOST =
        "dobakmiejudes-com-juara-pedes-bakmie-judes-897064305836.asia-east1.run.app"
    const val PREFS_NAME = "judes_kasir_prefs"
    const val KEY_FULLSCREEN = "is_fullscreen"
    const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    const val KEY_KIOSK_LOCKED = "is_kiosk_locked"
    const val KEY_KIOSK_PIN_HASH = "kiosk_pin_hash"
    const val KEY_KIOSK_PIN_SALT = "kiosk_pin_salt"
    const val KEY_PRINTER_ADDRESS = "printer_address"
    const val KEY_PRINTER_NAME = "printer_name"
    const val KEY_PRINTER_MODE = "printer_connection_mode"
    const val KEY_USB_DEVICE_NAME = "usb_printer_device_name"
    const val KEY_USB_DISPLAY_NAME = "usb_printer_display_name"
    const val KEY_PAPER_WIDTH = "printer_paper_width"
    const val KEY_INSTALL_GUIDE_DONE = "install_guide_completed_steps"
    const val KEY_TEXT_ZOOM = "web_text_zoom"
    const val KEY_SHIFT_DATE = "shift_checklist_date"
    const val KEY_OPEN_CHECKS = "shift_open_checks"
    const val KEY_CLOSE_CHECKS = "shift_close_checks"
    const val KEY_OPEN_ITEMS = "shift_open_custom_items"
    const val KEY_CLOSE_ITEMS = "shift_close_custom_items"
    const val KEY_DRAWER_HISTORY = "cash_drawer_history_json"
    const val KEY_SHIFT_NOTE = "shift_handover_note"
    const val KEY_SHIFT_NOTE_META = "shift_handover_note_meta"
    const val KEY_SHIFT_NOTES_HISTORY = "shift_notes_history_json"
    const val KEY_SHIFT_SCHEDULE = "shift_schedule_json"
    const val KEY_CASHIER_NAME = "active_cashier_name"
    const val KEY_CASHIER_LIST = "saved_cashier_list_json"
    const val KEY_PETTY_CASH_HISTORY = "petty_cash_history_json"
    const val KEY_DEFAULT_MODAL_AMOUNT = "default_modal_amount"
    const val KEY_PRINT_DARKNESS = "printer_darkness_level"
    const val KEY_PRINT_FEED_LINES = "printer_feed_lines"
    const val KEY_OUTLET_NAME = "store_outlet_name"
    const val KEY_MENU_PRICE_OVERRIDES = "menu_price_overrides_json"
    const val KEY_WEB_MENU_STORAGE_SNAPSHOT = "web_menu_storage_snapshot_json"
    const val PRINT_BRIDGE_NAME = "AndroidPrinter"
    const val MENU_BRIDGE_NAME = "AndroidMenu"
}
