
---

# APPENDIX (added 2026-12-21, same session)

## A. Transcribing from ALL_SOURCE(11.28.26).html — READ FIRST
- Structure: 17 pages, alphabetical files, TOC with anchor ids on p.1 (#enemy,
  #equipment, #fovsystem...). Each file header states exact "N lines | M bytes" —
  use that number to verify a heredoc landed complete.
- CRITICAL: dump content is HTML-escaped (&lt; &gt; &amp;). Unescape before writing
  any heredoc, or every generic (List<E>, Map<K,V>) and comparison (<, >, &&) breaks.
  Switch-expression arrows appear as -&gt; (Equipment.SetBonus.getDescription).
- Emoji literals (EnemyType skulls/clowns/ogres, Enemy fallback) may not survive
  terminal paste. After landing EnemyType/Enemy, `wc -c` against the dump's stated
  byte count and grep one emoji.
- Enum constant `CLown` (capital L) is canonical. Do NOT "fix" the spelling — other
  files reference it.
- Verified page hits (approx.): p.4–5 Enemy/EnemyType/Equipment/EquipmentActivity/
  DungeonLevel/DungeonManager; p.15 SecureRandomUtil-tail/SetBonusManager; p.16
  SoundManager; p.13 Pathfinder; p.6–7 ExperienceSystem/FOVSystem. Locate the rest
  via the p.1 TOC.

## B. Heredoc landing recipe (proven — this fixed ItemType)
After EVERY file write, before any rebuild:
  wc -l FILE && head -3 FILE && grep -c "SIGNATURE_TOKEN" FILE
Pass = line count matches dump header, package line intact on its own line,
declaration on next line, token count sane. Fail = re-emit. Terminal wrap can glue
lines silently; never trust a paste without this check. Always use quoted <<'EOF'.

## C. Seam contract — these pairs MUST agree after restore
- Player/Battle/etc. -> Character: protected fields x,y,maxHealth,currentHealth,
  attack,armor,dodgeChance,criticalChance; ctor (int,int,int,int); non-final;
  implements Serializable.
- Battle -> CombatSystem: `new CombatSystem(player, enemy)` (2-arg ctor), PUBLIC
  playerAttack()/enemyAttack(), awardRewards(...), getCombatLog().
- Battle/other -> Enemy: getCurrentHealth(), isDefeated() (== isDefeated||!isAlive),
  setDefeated(bool), getExperienceReward(), getGoldReward(), ctors
  (x,y,dungeon,type,name) and 9-arg boss ctor; leveling: setLevel/getLevel,
  applyLevelScaling() private.
- InventorySystem -> Equipment: inner class Equipment.SetBonus (with Type enum:
  ATTACK_UP,DEFENSE_UP,HEALTH_UP,DODGE_UP,CRIT_UP), getSetID(), getHpBonus(),
  isArtifact(), generateSetBonus(ItemType) public static.
- Enemy/spawners -> EnemyType: getEmoji/getBaseHealth/getBaseAttack/getBaseArmor/
  getBaseDodge/getXpReward, getRandomRegularMonster(int floor).
- DungeonManager -> GameBalance.MAX_DUNGEON_FLOOR (verify exists in the 61-line
  GameBalance during the consistency grep).
- MainActivity -> EquipmentActivity (launch) -> player.getInventory() +
  InventorySystem SetBonus API.
If a canonical restore makes a PATCHED file fail to compile, do not blanket-revert:
read the patched file's call site and reconcile the smaller side.

## D. Pre-restore error baseline (for judging progress)
~200 errors / 5 files approx.: Battle 26, CombatSystem 18, Enemy 4,
InventorySystem 38 residual (down from 114 pre-ItemType-fix), Player remainder.
EXPECTATION: after section-2 restores land correctly, the cross-seam errors vanish
~wholesale. Leftover errors should be few and localized — investigate those as real
merge conflicts, not noise. If counts stay high, suspect a heredoc didn't land
(Section B check) before suspecting logic.

## E. Batch history & open decisions
- Batch 6 (landed): compileSdk 36 / minSdk 26 / targetSdk 36, buildConfig true,
  manifest android:name=".KnightLightApplication", DEBUG_MODE=BuildConfig.DEBUG.
- Batches 1–5 (landed earlier, details summarized): patched Battle, Player,
  InventorySystem, GameView, MainActivity; BattleActivity/BattleView status
  uncertain ("?") — classify in step 1 before assuming.
- Open decisions: (1) Java VERSION_11 -> VERSION_17 bump — recommended YES,
  awaiting user one-liner; needed for Equipment switch expressions. (2) Autosave
  serialization replacement: KLS2 vs HMAC-tagged stream — post-green.

## F. Workflow notes
- User runs commands in Termux and pastes output back as attachments named
  pasted-content-YYYY-MM-DD...txt. Long outputs truncate; hence full-log + tally
  protocol, never tail -30.
- Preference: one variable at a time, explicit numbered commands, diagnose before
  emitting code. No code emitted without a diagnostic or dump citation backing it.
- /tmp unwritable; logs to ~/build.log. Wrapper is ./gradlew. lanterna jar in lib/
  is legitimate.
- Next-session first actions, in order: (1) user answers Java-17 question,
  (2) wc -lc classification of the 22 clean files, (3) restores in dependency order
  (main handoff, section NEXT SESSION EXECUTION ORDER), (4) tally rebuild.
