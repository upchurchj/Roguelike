#!/usr/bin/env python3
"""KnightLight: message history tray + full scrollback log for GameView.

Usage:  python apply_message_log.py [repo-root]   (default: .)

What it does (with .bak backups; aborts before writing if an anchor is off):
  * GameView - replaces the single message slot with a 40-entry ring buffer
               and a 3-line tray (newest at the bottom, older lines dimmer).
               Same text twice in a row bumps a counter instead of stacking.
  * GameView - duration now scales with length (2.5s .. 6s instead of fixed 2.5s).
  * GameView - tap the tray to open a scrollable "Message log" dialog
               (newest at bottom, floor headers); tap no longer walks the player.
  * GameView - colour by kind: MSG_INFO / MSG_LOOT / MSG_WARN / MSG_SYSTEM.
  * MainActivity - say(msg, kind) overload; loot lines from battle use MSG_LOOT.
"""
import os, re, shutil, sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."


def find(name):
    hits = []
    for dp, _, fs in os.walk(ROOT):
        if name in fs:
            hits.append(os.path.join(dp, name))
    if not hits:
        sys.exit("[!] %s not found under %s" % (name, os.path.abspath(ROOT)))
    if len(hits) > 1:
        pref = [h for h in hits if "/src/main/" in h.replace("\\", "/")]
        if pref:
            hits = pref
    return hits[0]


def sub1(pattern, repl, text, label):
    rx = re.compile(pattern, re.S)
    n = len(rx.findall(text))
    if n != 1:
        sys.exit("[!] %s: anchor matched %d times (need exactly 1) - nothing written"
                 % (label, n))
    return rx.sub(lambda m: repl, text, count=1)


FIELDS_AND_SHOWMSG = r'''    // ---- message history: live tray + full log ----
    public static final int MSG_INFO = 0, MSG_LOOT = 1, MSG_WARN = 2, MSG_SYSTEM = 3;
    private static final int MSG_LOG_MAX = 40;
    private static final int MSG_TRAY_MAX = 3;

    private static final class MsgEntry {
        final String text;
        final int kind;
        final int floor;
        long until;
        int repeat = 1;
        MsgEntry(String text, int kind, int floor, long until) {
            this.text = text; this.kind = kind; this.floor = floor; this.until = until;
        }
    }

    private final java.util.ArrayDeque<MsgEntry> messageLog =
            new java.util.ArrayDeque<MsgEntry>();

    /** Shows a transient message centred in the black gap just above the controls. */
    public void showMessage(CharSequence text) { showMessage(text, MSG_INFO); }

    /** kind: MSG_INFO / MSG_LOOT / MSG_WARN / MSG_SYSTEM. */
    public void showMessage(CharSequence text, int kind) {
        if (text == null || text.length() == 0) return;
        String s = text.toString().trim();
        if (s.isEmpty()) return;
        long now = android.os.SystemClock.uptimeMillis();
        long dur = messageDurationFor(s);
        int floor = 0;
        if (game != null && game.getDungeonManager() != null) {
            try { floor = game.getDungeonManager().getCurrentFloor(); }
            catch (Exception ignored) { }
        }
        MsgEntry newest = messageLog.peekFirst();
        if (newest != null && newest.until >= now
                && newest.text.equals(s) && newest.kind == kind) {
            newest.repeat++;
            newest.until = now + dur;
        } else {
            messageLog.addFirst(new MsgEntry(s, kind, floor, now + dur));
            while (messageLog.size() > MSG_LOG_MAX) messageLog.removeLast();
        }
        messageText = text;
        messageUntil = now + dur;
        if (handler != null) {
            handler.removeCallbacks(messageClear);
            handler.postDelayed(messageClear, dur);
        }
        invalidate();
    }

    private static long messageDurationFor(String s) {
        long d = 1600L + 45L * s.length();
        return Math.max(2500L, Math.min(6000L, d));
    }

    private static int messageColor(int kind) {
        switch (kind) {
            case MSG_LOOT: return 0xFFFFE066;
            case MSG_WARN: return 0xFFFF7070;
            case MSG_SYSTEM: return 0xFFBFBFD8;
            default: return 0xFFFFFFFF;
        }
    }

    /** Newest-first live entries, up to MSG_TRAY_MAX. Returns how many were collected. */
    private int collectTray(MsgEntry[] out, long now) {
        int n = 0;
        for (MsgEntry e : messageLog) {
            if (e.until < now) continue;
            out[n++] = e;
            if (n == MSG_TRAY_MAX) break;
        }
        return n;
    }

    private boolean isMessageTrayTap(float x, float y) {
        if (messageLog.isEmpty()) return false;
        if (gameAreaHeight <= statusHeight + Math.round(dp(56))) return false;
        MsgEntry[] tmp = new MsgEntry[MSG_TRAY_MAX];
        int n = collectTray(tmp, android.os.SystemClock.uptimeMillis());
        if (n == 0) return false;
        float cy = gameAreaHeight - dp(28);
        float top = cy - (n - 1) * dp(22) - dp(18);
        float bottom = cy + dp(8);
        return y >= top && y <= bottom;
    }

    /** Full scrollback for this run: tap the message tray to open it. */
    private void showMessageLogDialog() {
        if (messageLog.isEmpty()) return;
        long now = android.os.SystemClock.uptimeMillis();
        StringBuilder sb = new StringBuilder();
        int prevFloor = -1;
        java.util.Iterator<MsgEntry> it = messageLog.descendingIterator();
        while (it.hasNext()) {
            MsgEntry e = it.next();
            if (e.floor > 0 && e.floor != prevFloor) {
                if (sb.length() > 0) sb.append('\n');
                sb.append("\u2014 Floor ").append(e.floor).append(" \u2014\n");
                prevFloor = e.floor;
            }
            sb.append(e.text);
            if (e.repeat > 1) sb.append("  \u00D7").append(e.repeat);
            if (e.until < now) sb.append("   (earlier)");
            sb.append('\n');
        }
        final android.widget.TextView tv = new android.widget.TextView(getContext());
        tv.setText(sb.toString().trim());
        tv.setPadding(48, 32, 48, 32);
        tv.setTextSize(13f);
        final android.widget.ScrollView sv = new android.widget.ScrollView(getContext());
        sv.addView(tv);
        new androidx.appcompat.app.AlertDialog.Builder(getContext())
                .setTitle("Message log")
                .setView(sv)
                .setPositiveButton("Close", null)
                .show();
        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(android.view.View.FOCUS_DOWN); }
        });
    }
'''

DRAW_MSG = r'''    private void drawMessage(Canvas canvas, int w) {
        if (w <= 0 || messageLog.isEmpty()) return;
        long now = android.os.SystemClock.uptimeMillis();
        MsgEntry[] tray = new MsgEntry[MSG_TRAY_MAX];
        int n = collectTray(tray, now);
        if (n == 0) return;
        if (gameAreaHeight <= statusHeight + Math.round(dp(56))) return;
        if (msgPaint == null) {
            msgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            msgPaint.setTextAlign(Paint.Align.CENTER);
            msgPaint.setFakeBoldText(true);
            msgBgPaint = fill(0xCC000000);
        }
        float cx = w / 2f;
        float lineH = dp(22);
        float cy = gameAreaHeight - dp(28);
        float maxTextW = Math.max(dp(40), w - dp(24) - dp(20));
        for (int i = 0; i < n; i++) {
            MsgEntry e = tray[i];                        // 0 = newest, drawn lowest
            float y = cy - i * lineH;
            if (y - dp(18) < statusHeight + dp(2)) break;   // never ride up into the HUD
            String s = e.text;
            if (e.repeat > 1) s = s + "  \u00D7" + e.repeat;
            float ts = Math.max(dp(11), dp(15) * (1f - 0.1f * i));
            msgPaint.setTextSize(ts);
            while (ts > dp(10) && msgPaint.measureText(s) > maxTextW) {
                ts *= 0.94f;
                msgPaint.setTextSize(ts);
            }
            float tw = Math.min(msgPaint.measureText(s), maxTextW);
            int alpha = Math.max(96, 235 - i * 70);
            msgPaint.setColor((messageColor(e.kind) & 0x00FFFFFF) | (alpha << 24));
            msgBgPaint.setAlpha(Math.max(90, 204 - i * 50));
            rectF.set(cx - tw / 2f - dp(10), y - dp(17), cx + tw / 2f + dp(10), y + dp(6));
            canvas.drawRoundRect(rectF, dp(10), dp(10), msgBgPaint);
            int save = canvas.save();
            canvas.clipRect(rectF);
            canvas.drawText(s, cx, y, msgPaint);
            canvas.restoreToCount(save);
        }
    }'''

TOUCH_ANCHOR = r'''        // Tap to move
        if (y >= statusHeight && y < gameAreaHeight) {
            handleTapMove(x, y);
        }'''

TOUCH_REPL = r'''        // Message tray: a tap opens the log instead of walking the player.
        if (isMessageTrayTap(xi, yi)) { showMessageLogDialog(); return; }

        // Tap to move
        if (y >= statusHeight && y < gameAreaHeight) {
            handleTapMove(x, y);
        }'''

SAY_ANCHOR = r'''    private void say(CharSequence msg) {
        if (gameView != null) gameView.showMessage(msg);
    }
'''

SAY_REPL = r'''    private void say(CharSequence msg) {
        if (gameView != null) gameView.showMessage(msg);
    }

    private void say(CharSequence msg, int kind) {
        if (gameView != null) gameView.showMessage(msg, kind);
    }
'''


def patch_gameview(src, path):
    if "MSG_TRAY_MAX" in src:
        print("= %s already patched" % path)
        return None
    s = sub1(
        r'    /\*\* Shows a transient message centred in the black gap just above the controls\. \*/\n'
        r'    public void showMessage\(CharSequence text\) \{.*?\n    \}\n',
        FIELDS_AND_SHOWMSG, src, "GameView showMessage")
    s = sub1(
        r'    private void drawMessage\(Canvas canvas, int w\) \{.*?\n    \}\n\n    private void drawVignette',
        DRAW_MSG + "\n\n    private void drawVignette", s, "GameView drawMessage")
    s = sub1(re.escape(TOUCH_ANCHOR), TOUCH_REPL, s, "GameView handleTouchDown")
    return s


def patch_main(src, path):
    changed = False
    if "say(CharSequence msg, int kind)" not in src:
        src = sub1(re.escape(SAY_ANCHOR), SAY_REPL, src, "MainActivity say overload")
        changed = True
    n = src.count("say(lootMsg);")
    if n:
        src = src.replace("say(lootMsg);", "say(lootMsg, GameView.MSG_LOOT);")
        print("  loot lines recoloured: %d" % n)
        changed = True
    elif 'getStringExtra("lootMessage")' not in src:
        print("  note: loot patch not found - run apply_loot_message_fix.py first for the loot line")
    return src if changed else None


def run(name, fn):
    p = find(name)
    old = open(p, encoding="utf-8").read()
    new = fn(old, p)
    if new is None or new == old:
        return None
    return (p, new)


jobs = [j for j in (run("GameView.java", patch_gameview),
                    run("MainActivity.java", patch_main)) if j]

if not jobs:
    print("Nothing to write - already patched.")
    sys.exit(0)

for p, _ in jobs:
    bak = p + ".bak"
    if not os.path.exists(bak):
        shutil.copy2(p, bak)
        print("backup :", bak)
for p, new in jobs:
    open(p, "w", encoding="utf-8").write(new)
    print("patched:", p)

print("\nDone. Rebuild with:  ./gradlew assembleDebug")
