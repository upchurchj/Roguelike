#!/usr/bin/env python3
"""KnightLight: move battle loot toasts into GameView's inline message line.

Usage:  python apply_loot_message_fix.py [repo-root]   (default: .)

Edits (with .bak backups; aborts before writing if any anchor is not found):
  * BattleActivity.java - stop firing a Toast per loot log line and for the boss;
                          collect them into one "lootMessage" result extra.
  * MainActivity.java   - read "lootMessage" and show it via say() -> GameView.showMessage();
                          re-show it after the LevelUpDialog closes.
  * GameView.java       - shrink-to-fit + clip drawMessage() so long loot text fits.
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
    rx = re.compile(pattern)
    n = len(rx.findall(text))
    if n != 1:
        sys.exit("[!] %s: anchor matched %d times (need exactly 1) - nothing written" % (label, n))
    return rx.sub(lambda m: repl, text, count=1)

def sub1f(pattern, fn, text, label):
    rx = re.compile(pattern)
    n = len(rx.findall(text))
    if n != 1:
        sys.exit("[!] %s: anchor matched %d times (need exactly 1) - nothing written" % (label, n))
    return rx.sub(fn, text, count=1)

def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()

def build_battle(src, path):
    if '"lootMessage"' in src:
        print("= %s already patched" % path)
        return None
    s = sub1(r'boolean battleWon = state == Battle\.State\.VICTORY;',
             'boolean battleWon = state == Battle.State.VICTORY;\n'
             '        StringBuilder lootMsg = new StringBuilder();',
             src, 'BattleActivity declare lootMsg')
    s = sub1(r'// FIXED: single loot-toast pass[^\n]*',
             '// Loot lines are collected into one message, shown inline on the main screen.',
             s, 'BattleActivity comment')
    s = sub1(r'Toast\.makeText\(this,\s*"[^"]*"\s*\+\s*entry,\s*Toast\.LENGTH_LONG\)\.show\(\);',
             'String clean = entry.replace("\\uD83D\\uDC8E", "").trim();\n'
             '                    if (lootMsg.length() > 0) lootMsg.append("  \\u2022  ");\n'
             '                    lootMsg.append(clean);',
             s, 'BattleActivity loot toast')
    s = sub1(r'Toast\.makeText\(this,\s*"[^"]*BOSS DEFEATED[^"]*"\s*\+\s*nextFloor,\s*Toast\.LENGTH_LONG\)\.show\(\);',
             'if (lootMsg.length() > 0) lootMsg.append("  \\u2022  ");\n'
             '                lootMsg.append("\\uD83D\\uDC09 BOSS DEFEATED! Find the \\uD83D\\uDEAA stairs to descend to Floor ")\n'
             '                        .append(nextFloor);',
             s, 'BattleActivity boss toast')
    s = sub1(r'Intent resultIntent = new Intent\(\);',
             'Intent resultIntent = new Intent();\n'
             '        if (lootMsg.length() > 0) resultIntent.putExtra("lootMessage", lootMsg.toString());',
             s, 'BattleActivity resultIntent')
    return s

def build_main(src, path):
    if 'getStringExtra("lootMessage")' in src:
        print("= %s already patched" % path)
        return None
    s = sub1(r'String defeatedEnemyId = data\.getStringExtra\("enemyId"\);',
             'String defeatedEnemyId = data.getStringExtra("enemyId");\n'
             '            String lootMsg = data.getStringExtra("lootMessage");',
             src, 'MainActivity read lootMessage')
    s = sub1f(r'(LevelUpDialog\.show\(this, lvlPlayer, \(\) -> \{\n)(\s*)(gameView\.invalidate\(\);)(\n)',
              lambda m: (m.group(1) + m.group(2) + m.group(3) + '\n' +
                         m.group(2) + 'if (lootMsg != null && !lootMsg.isEmpty()) say(lootMsg);' + m.group(4)),
              s, 'MainActivity level-up callback')
    def end_rep(m):
        return (m.group(1) + 'gameView.invalidate();' +
                '\n' + m.group(1) + 'if (lootMsg != null && !lootMsg.isEmpty()) say(lootMsg);' +
                m.group(3))
    s = sub1f(r'(\n\s*)(gameView\.invalidate\(\);)(\n\s*\} catch \(Exception e\) \{)',
              end_rep, s, 'MainActivity end of handleBattleResult')
    return s

def build_gameview(src, path):
    if 'maxTextW' in src:
        print("= %s already patched" % path)
        return None
    pat = (r'float tw = msgPaint\.measureText\(s\);\s*\n\s*'
           r'rectF\.set\(cx - tw / 2f - dp\(10\), cy - dp\(17\), cx \+ tw / 2f \+ dp\(10\), cy \+ dp\(6\)\);\s*\n\s*'
           r'canvas\.drawRoundRect\(rectF, dp\(10\), dp\(10\), msgBgPaint\);\s*\n\s*'
           r'canvas\.drawText\(s, cx, cy, msgPaint\);')
    repl = ('float maxTextW = Math.max(dp(40), w - dp(24) - dp(20));\n'
            '        float ts = dp(15);\n'
            '        msgPaint.setTextSize(ts);\n'
            '        while (ts > dp(10) && msgPaint.measureText(s) > maxTextW) {\n'
            '            ts *= 0.94f;\n'
            '            msgPaint.setTextSize(ts);\n'
            '        }\n'
            '        float tw = Math.min(msgPaint.measureText(s), maxTextW);\n'
            '        rectF.set(cx - tw / 2f - dp(10), cy - dp(17), cx + tw / 2f + dp(10), cy + dp(6));\n'
            '        canvas.drawRoundRect(rectF, dp(10), dp(10), msgBgPaint);\n'
            '        int msgSave = canvas.save();\n'
            '        canvas.clipRect(rectF);\n'
            '        canvas.drawText(s, cx, cy, msgPaint);\n'
            '        canvas.restoreToCount(msgSave);')
    return sub1(pat, repl, src, 'GameView drawMessage')

jobs = []
for name, fn in (("BattleActivity.java", build_battle),
                 ("MainActivity.java", build_main),
                 ("GameView.java", build_gameview)):
    p = find(name)
    old = read(p)
    new = fn(old, p)
    if new is not None and new != old:
        jobs.append((p, new))

if not jobs:
    print("Nothing to write - already patched.")
    sys.exit(0)

for p, _ in jobs:
    bak = p + ".bak"
    if not os.path.exists(bak):
        shutil.copy2(p, bak)
        print("backup :", bak)
for p, new in jobs:
    with open(p, "w", encoding="utf-8") as f:
        f.write(new)
    print("patched:", p)

print("\nDone. Rebuild with:  ./gradlew assembleDebug")
