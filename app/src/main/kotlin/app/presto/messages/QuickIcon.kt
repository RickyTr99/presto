package app.presto.messages

import androidx.annotation.DrawableRes
import app.presto.R

/**
 * The icons a quick message can have (line icons, 24 dp grid). The phone draws [path]; Android Auto
 * takes the same path from [drawable] (res/drawable/qi_*.xml), since its templates only take resources.
 */
enum class QuickIcon(val path: String, @param:DrawableRes val drawable: Int) {
    Car("M5 16v2.5M19 16v2.5M3.5 16h17v-4l-2-5.2A2 2 0 0 0 16.6 5.5H7.4a2 2 0 0 0-1.9 1.3L3.5 12zM3.5 12h17M7 14h.01M17 14h.01", R.drawable.qi_car),
    Go("M5 12h14M13 6l6 6-6 6", R.drawable.qi_go),
    Late("M12 7v5l3 2M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z", R.drawable.qi_late),
    Home("M4 11l8-6.5 8 6.5M6 9.5V19h12V9.5M10 19v-5h4v5", R.drawable.qi_home),
    Flag("M5 21V4M5 4h11l-2 4 2 4H5", R.drawable.qi_flag),
    Place("M12 21s-6.5-5.6-6.5-11a6.5 6.5 0 0 1 13 0c0 5.4-6.5 11-6.5 11zM12 12.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z", R.drawable.qi_place),
    Work("M4 8h16v11H4zM9 8V5h6v3", R.drawable.qi_work),
    Heart("M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z", R.drawable.qi_heart),
    Phone("M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2", R.drawable.qi_phone),
    Shop("M4 5h2l2 10h10l2-7H7M9 20h.01M17 20h.01", R.drawable.qi_shop),
    Ok("M5 12.5l4.5 4.5L19 7.5", R.drawable.qi_ok),
    Chat("M4 5h16v11H9l-5 4z", R.drawable.qi_chat);

    companion object {
        fun of(name: String): QuickIcon = entries.firstOrNull { it.name == name } ?: Car
    }
}
