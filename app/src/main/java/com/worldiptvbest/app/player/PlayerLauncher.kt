package com.worldiptvbest.app.player

import android.content.Context
import android.content.Intent
import com.worldiptvbest.app.data.iptv.Playable

object PlayerLauncher {
    const val EXTRA_URL = "url"
    const val EXTRA_TITLE = "title"
    const val EXTRA_LOGO = "logo"
    const val EXTRA_TYPE = "type"
    const val EXTRA_GROUP = "group"
    const val EXTRA_TVG = "tvg"
    const val EXTRA_UA = "ua"
    const val EXTRA_REF = "ref"

    fun play(context: Context, p: Playable) {
        context.startActivity(
            Intent(context, PlayerActivity::class.java)
                .putExtra(EXTRA_URL, p.url)
                .putExtra(EXTRA_TITLE, p.title)
                .putExtra(EXTRA_LOGO, p.logo)
                .putExtra(EXTRA_TYPE, p.type)
                .putExtra(EXTRA_GROUP, p.groupTitle)
                .putExtra(EXTRA_TVG, p.tvgId)
                .putExtra(EXTRA_UA, p.userAgent)
                .putExtra(EXTRA_REF, p.referrer)
        )
    }

    fun fromIntent(intent: Intent): Playable? {
        val url = intent.getStringExtra(EXTRA_URL) ?: return null
        return Playable(
            url = url,
            title = intent.getStringExtra(EXTRA_TITLE) ?: "",
            logo = intent.getStringExtra(EXTRA_LOGO),
            type = intent.getStringExtra(EXTRA_TYPE) ?: "LIVE",
            groupTitle = intent.getStringExtra(EXTRA_GROUP),
            tvgId = intent.getStringExtra(EXTRA_TVG),
            userAgent = intent.getStringExtra(EXTRA_UA),
            referrer = intent.getStringExtra(EXTRA_REF)
        )
    }
}
