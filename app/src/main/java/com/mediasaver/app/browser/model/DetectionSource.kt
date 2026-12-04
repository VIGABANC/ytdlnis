package com.mediasaver.app.browser.model

enum class DetectionSource {
    DOM_VIDEO,
    DOM_AUDIO,
    SOURCE_ELEMENT,
    OPEN_GRAPH,
    JSON_LD,
    HLS_MANIFEST,
    DASH_MANIFEST,
    NETWORK_INTERCEPT,
    PAGE_RESOLVED,
    YT_DLP,
    /** Generic player configuration object (e.g. flashvars-style mediaDefinitions). */
    PLAYER_CONFIG,
    /** Video card or anchor link representing an individual playable video. */
    VIDEO_CARD
}

