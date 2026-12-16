package com.phonecast.screen

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Receives input messages from the browser and replays them on the phone.
 * Touches are kept as live, continuing strokes (multi-touch capable) so dragging follows the mouse in real time.
 *
 * Messages: d,id,x,y  m,id,x,y  u,id,x,y   (x,y are 0..1 of the screen)
 *           k,action  s,x,y,dx,dy  t,text  b  e  x
 */
class ControlService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: ControlService? = null

        fun available(): Boolean = instance != null

        fun handle(msg: String) {
            val s = instance ?: return
            s.main.post { s.process(msg) }
        }
    }

    private class Ptr(val id: Int, var tx: Float, var ty: Float) {
        var lx = tx
        var ly = ty
        var stroke: GestureDescription.StrokeDescription? = null
        var up = false
        var ended = false
    }

    private val main = Handler(Looper.getMainLooper())
    private val list = ArrayList<Ptr>()
    private val byId = HashMap<Int, Ptr>()
    private var inFlight = false
    private var lastDispatch = 0L
    private val keepRunnable = Runnable { pump(true) }

    private val callback = object : AccessibilityService.GestureResultCallback() {
        override fun onCompleted(gestureDescription: GestureDescription?) {
            done(false)
        }

        override fun onCancelled(gestureDescription: GestureDescription?) {
            done(true)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    // ---------- message handling ----------

    private fun screenSize(): Pair<Float, Float> {
        val m = DisplayMetrics()
        val dm = getSystemService(DisplayManager::class.java)
        @Suppress("DEPRECATION")
        dm.getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m)
        return Pair(m.widthPixels.toFloat(), m.heightPixels.toFloat())
    }

    private fun process(msg: String) {
        try {
            when (msg[0]) {
                'd', 'm', 'u' -> {
                    val p = msg.split(",")
                    if (p.size < 4) return
                    val id = p[1].toInt()
                    val (w, h) = screenSize()
                    val x = (p[2].toFloat() * w).coerceIn(0f, w - 1f)
                    val y = (p[3].toFloat() * h).coerceIn(0f, h - 1f)
                    when (msg[0]) {
                        'd' -> down(id, x, y)
                        'm' -> move(id, x, y)
                        else -> up(id, x, y)
                    }
                }
                'k' -> globalAction(msg.substring(2))
                's' -> {
                    val p = msg.split(",")
                    if (p.size < 5) return
                    val (w, h) = screenSize()
                    val x1 = (p[1].toFloat() * w).coerceIn(0f, w - 1f)
                    val y1 = (p[2].toFloat() * h).coerceIn(0f, h - 1f)
                    val x2 = ((p[1].toFloat() + p[3].toFloat()) * w).coerceIn(0f, w - 1f)
                    val y2 = ((p[2].toFloat() + p[4].toFloat()) * h).coerceIn(0f, h - 1f)
                    swipe(x1, y1, x2, y2, 150)
                }
                't' -> typeText(msg.substring(2))
                'b' -> backspace()
                'e' -> enter()
                'x' -> releaseAll()
            }
        } catch (_: Exception) {
        }
    }

    // ---------- touch engine ----------

    private fun down(id: Int, x: Float, y: Float) {
        val old = byId[id]
        if (old != null && !old.up) {
            old.tx = x
            old.ty = y
            pump()
            return
        }
        if (list.size >= GestureDescription.getMaxStrokeCount()) return
        val p = Ptr(id, x, y)
        list.add(p)
        byId[id] = p
        pump()
    }

    private fun move(id: Int, x: Float, y: Float) {
        val p = byId[id] ?: return
        if (p.up) return
        p.tx = x
        p.ty = y
        pump()
    }

    private fun up(id: Int, x: Float, y: Float) {
        val p = byId[id] ?: return
        if (p.up) return
        p.tx = x
        p.ty = y
        p.up = true
        pump()
    }

    private fun releaseAll() {
        for (p in list) {
            if (!p.up) p.up = true
        }
        pump()
    }

    private fun pump(keep: Boolean = false) {
        main.removeCallbacks(keepRunnable)
        if (inFlight || list.isEmpty()) return

        val dirty = list.any { it.stroke == null || it.up || it.tx != it.lx || it.ty != it.ly }
        if (!dirty && !keep) {
            main.postDelayed(keepRunnable, 250)
            return
        }

        val now = SystemClock.uptimeMillis()
        val dur = if (keep && !dirty) 20L else (now - lastDispatch).coerceIn(8L, 60L)
        val b = GestureDescription.Builder()
        val batch = ArrayList<Ptr>()

        for (p in list) {
            if (p.ended) continue
            val path = Path()
            val prev = p.stroke
            val s: GestureDescription.StrokeDescription
            if (prev == null) {
                path.moveTo(p.tx, p.ty)
                s = if (p.up) {
                    GestureDescription.StrokeDescription(path, 0, 30, false)
                } else {
                    GestureDescription.StrokeDescription(path, 0, 1, true)
                }
            } else {
                path.moveTo(p.lx, p.ly)
                if (p.tx != p.lx || p.ty != p.ly) path.lineTo(p.tx, p.ty)
                s = prev.continueStroke(path, 0, dur, !p.up)
            }
            b.addStroke(s)
            p.stroke = s
            p.lx = p.tx
            p.ly = p.ty
            if (p.up) p.ended = true
            batch.add(p)
        }
        if (batch.isEmpty()) return

        inFlight = true
        lastDispatch = now
        val ok = try {
            dispatchGesture(b.build(), callback, main)
        } catch (_: Exception) {
            false
        }
        if (!ok) {
            inFlight = false
            list.clear()
            byId.clear()
        }
    }

    private fun done(cancelled: Boolean) {
        inFlight = false
        if (cancelled) {
            list.clear()
            byId.clear()
            return
        }
        val iter = list.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            if (p.ended) {
                iter.remove()
                if (byId[p.id] === p) byId.remove(p.id)
            }
        }
        pump()
    }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, dur: Long) {
        if (inFlight || list.isNotEmpty()) return
        val path = Path()
        path.moveTo(x1, y1)
        path.lineTo(x2, y2)
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, dur))
            .build()
        inFlight = true
        val ok = try {
            dispatchGesture(g, callback, main)
        } catch (_: Exception) {
            false
        }
        if (!ok) inFlight = false
    }

    // ---------- buttons ----------

    private fun globalAction(name: String) {
        val a = when (name) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notif" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick" -> GLOBAL_ACTION_QUICK_SETTINGS
            "power" -> GLOBAL_ACTION_POWER_DIALOG
            "lock" -> GLOBAL_ACTION_LOCK_SCREEN
            "shot" -> GLOBAL_ACTION_TAKE_SCREENSHOT
            else -> return
        }
        performGlobalAction(a)
    }

    // ---------- typing ----------

    private fun focusedInput(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        return root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
    }

    private fun setNodeText(node: AccessibilityNodeInfo, text: String, cursor: Int) {
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        val sel = Bundle()
        sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
        sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel)
    }

    private fun typeText(s: String) {
        val node = focusedInput() ?: return
        val cur = if (node.isShowingHintText) "" else (node.text?.toString() ?: "")
        var a = node.textSelectionStart
        var b = node.textSelectionEnd
        if (a < 0 || b < 0) {
            a = cur.length
            b = cur.length
        }
        val st = minOf(a, b).coerceIn(0, cur.length)
        val en = maxOf(a, b).coerceIn(0, cur.length)
        setNodeText(node, cur.substring(0, st) + s + cur.substring(en), st + s.length)
    }

    private fun backspace() {
        val node = focusedInput() ?: return
        val cur = if (node.isShowingHintText) "" else (node.text?.toString() ?: "")
        var a = node.textSelectionStart
        var b = node.textSelectionEnd
        if (a < 0 || b < 0) {
            a = cur.length
            b = cur.length
        }
        var st = minOf(a, b).coerceIn(0, cur.length)
        val en = maxOf(a, b).coerceIn(0, cur.length)
        if (st == en) {
            if (st == 0) return
            st -= 1
        }
        setNodeText(node, cur.substring(0, st) + cur.substring(en), st)
    }

    private fun enter() {
        val node = focusedInput() ?: return
        val ok = node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        if (!ok) typeText("\n")
    }
}
