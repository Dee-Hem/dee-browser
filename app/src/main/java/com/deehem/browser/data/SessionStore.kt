package com.deehem.browser.data

import android.os.Bundle
import android.os.Parcel
import com.deehem.browser.model.ClosedTab
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class PersistedTab(
    val id: String,
    val url: String,
    val title: String,
    val desktop: Boolean,
    val zoom: Int,
    val muted: Boolean,
    val pinned: Boolean,
    val groupId: Long?
)

data class PersistedPane(
    val tabs: List<PersistedTab>,
    val activeIndex: Int
)

data class PersistedSession(
    val panes: List<PersistedPane>,
    val closed: List<ClosedTab>
)

/** Stores the tab graph in JSON and each WebView's back/forward state as a Parcel blob. */
class SessionStore(private val dir: File) {

    private val sessionFile = File(dir, "session.json")

    fun saveSession(session: PersistedSession) {
        try {
            if (!dir.exists()) dir.mkdirs()
            val root = JSONObject()
            val panesJson = JSONArray()
            session.panes.forEach { pane ->
                val p = JSONObject()
                val tabsJson = JSONArray()
                pane.tabs.forEach { tab ->
                    tabsJson.put(
                        JSONObject()
                            .put("id", tab.id)
                            .put("url", tab.url)
                            .put("title", tab.title)
                            .put("desktop", tab.desktop)
                            .put("zoom", tab.zoom)
                            .put("muted", tab.muted)
                            .put("pinned", tab.pinned)
                            .put("groupId", tab.groupId ?: JSONObject.NULL)
                    )
                }
                p.put("tabs", tabsJson)
                p.put("active", pane.activeIndex)
                panesJson.put(p)
            }
            root.put("panes", panesJson)
            val closedJson = JSONArray()
            session.closed.forEach { c ->
                closedJson.put(JSONObject().put("url", c.url).put("title", c.title).put("at", c.closedAt))
            }
            root.put("closed", closedJson)
            sessionFile.writeText(root.toString())
        } catch (_: Throwable) {
        }
    }

    fun loadSession(): PersistedSession? {
        try {
            if (!sessionFile.exists()) return null
            val root = JSONObject(sessionFile.readText())
            val panesJson = root.optJSONArray("panes") ?: return null
            val panes = ArrayList<PersistedPane>()
            for (i in 0 until panesJson.length()) {
                val p = panesJson.getJSONObject(i)
                val tabsJson = p.optJSONArray("tabs") ?: JSONArray()
                val tabs = ArrayList<PersistedTab>()
                for (j in 0 until tabsJson.length()) {
                    val t = tabsJson.getJSONObject(j)
                    val group = if (t.isNull("groupId")) null else t.optLong("groupId")
                    tabs.add(
                        PersistedTab(
                            id = t.optString("id"),
                            url = t.optString("url"),
                            title = t.optString("title"),
                            desktop = t.optBoolean("desktop"),
                            zoom = t.optInt("zoom", 100),
                            muted = t.optBoolean("muted"),
                            pinned = t.optBoolean("pinned"),
                            groupId = group
                        )
                    )
                }
                panes.add(PersistedPane(tabs, p.optInt("active", 0)))
            }
            val closed = ArrayList<ClosedTab>()
            val closedJson = root.optJSONArray("closed") ?: JSONArray()
            for (i in 0 until closedJson.length()) {
                val c = closedJson.getJSONObject(i)
                closed.add(ClosedTab(c.optString("url"), c.optString("title"), c.optLong("at")))
            }
            return PersistedSession(panes, closed)
        } catch (_: Throwable) {
            return null
        }
    }

    fun saveWebState(tabId: String, bundle: Bundle) {
        try {
            if (!dir.exists()) dir.mkdirs()
            val parcel = Parcel.obtain()
            bundle.writeToParcel(parcel, 0)
            val bytes = parcel.marshall()
            parcel.recycle()
            File(dir, "state-$tabId.bin").writeBytes(bytes)
        } catch (_: Throwable) {
        }
    }

    fun loadWebState(tabId: String): Bundle? {
        try {
            val file = File(dir, "state-$tabId.bin")
            if (!file.exists()) return null
            val bytes = file.readBytes()
            val parcel = Parcel.obtain()
            parcel.unmarshall(bytes, 0, bytes.size)
            parcel.setDataPosition(0)
            val bundle = Bundle.CREATOR.createFromParcel(parcel)
            parcel.recycle()
            return bundle
        } catch (_: Throwable) {
            return null
        }
    }

    fun deleteWebState(tabId: String) {
        try {
            File(dir, "state-$tabId.bin").delete()
        } catch (_: Throwable) {
        }
    }

    fun clear() {
        try {
            dir.listFiles()?.forEach { it.delete() }
        } catch (_: Throwable) {
        }
    }
}
