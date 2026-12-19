package com.studentos.launcher.tools.search

import android.content.Context
import com.studentos.launcher.R

/** The local start page: a search box and nothing else (no news, no Discover feed, no trending topics). */
object SearchPage {
    fun html(context: Context): String {
        val hint = context.getString(R.string.search_hint).replace("\"", "&quot;")
        val rtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        return """
            <!doctype html><html dir="${if (rtl) "rtl" else "ltr"}"><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              html,body{height:100%;margin:0;background:#14161f;color:#e6e8f5;font-family:sans-serif}
              body{display:flex;align-items:center;justify-content:center}
              form{width:88%;max-width:520px;display:flex;gap:8px}
              input[type=search]{flex:1;font-size:17px;padding:13px 18px;border-radius:26px;border:1px solid #3a3e58;background:#23263a;color:#fff;outline:none}
              button{font-size:17px;padding:0 18px;border-radius:26px;border:0;background:#3b5bdb;color:#fff}
            </style></head><body>
            <form action="https://www.google.com/search" method="get">
              <input type="search" name="q" placeholder="$hint" autocomplete="off">
              <button type="submit">&#128269;</button>
            </form></body></html>
        """.trimIndent()
    }
}
