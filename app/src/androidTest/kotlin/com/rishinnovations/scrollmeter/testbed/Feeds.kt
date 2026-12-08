package com.rishinnovations.scrollmeter.testbed

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.rishinnovations.scrollmeter.test.R

private fun tall(activity: Activity, idRes: Int?): ScrollView {
    val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    repeat(80) { i ->
        list.addView(
            TextView(activity).apply { text = "Item $i"; textSize = 28f; setBackgroundColor(if (i % 2 == 0) Color.LTGRAY else Color.WHITE) },
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 700),
        )
    }
    return ScrollView(activity).apply {
        idRes?.let { id = it }
        addView(list)
    }
}

/** A home feed: scrollable, but not a Reels or Shorts player. */
class FeedActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(tall(this, null))
    }
}

/** A full screen list with a player-like id, standing in for a Reels or Shorts player. */
class PlayerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(tall(this, R.id.shorts_player_container))
    }
}
