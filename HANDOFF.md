# KnightLight — Handoff (2026-12-25)

## Project
Android single-module roguelike, `com.knightlight.game`, developed in Termux at `~/roguelike`. Offline game: no network, no accounts, no server. The 26-page full-source audit `code-dump.txt` is in the workspace (quote page numbers when citing it). The file-by-file codebase reference and security audit are in this chat's earlier messages — search them rather than re-deriving. The 2026-12-21 appendix (HTML transcription recipe, seam contract, batch history) is kept as `HANDOFF-appendix-2026-12-21.md`.

## Current state: green build, green tests
- `./gradlew compileDebugJavaWithJavac compileReleaseJavaWithJavac -q` -> OK
- `./gradlew testDebugUnitTest` -> both classes pass:
  - `PlaythroughTest` 3/3: `everyEnemyTypeCanBeFought` (28/28 types), `levelUpPathReachesMax`, `ninetyNineFloorBotRun` (99 floors, ~2850 battles, ~195 chests, ~2500 gold tiles, 495 merchant buys, ~1080 forge tries, level 100, no exceptions).
  - `SaveGameManagerTest` 14/14: signed round trip (floor, player/stairs coords, counters, map grid, explored, player level/gold/inventory, enemy name/HP), tampered payload, tampered tag, truncated file, unknown version, trailing bytes, allowlist rejection (`java.io.File`), non-`SaveGameData` payload, legacy accept-once-upgrade, legacy missing sidecar, legacy wrong checksum, `clearAutosave`, missing file, empty file.
- HEAD `5adc6c3` on `feature/integrate-new-systems`, ahead of origin by 3; verified from a clean worktree (compile + both test classes).
- `assembleRelease` **fails** on `validateSigningRelease: Keystore file not set` — release was previously signed outside Gradle. Unresolved, cosmetic blocker only (release source set compiles fine).
- Verified via `aapt2 dump xmltree` on both APKs: only `MainActivity` exported (LAUNCHER), other three activities `exported=false`, `allowBackup=false`, `debuggable` only in debug APK, no cleartext traffic config. User also confirmed empirically: 10k ATK debug stat does not work in the signed APK — `BuildConfig.DEBUG` gating works.

Pre-push check (catches untracked classes and broken commits — it did once):
`git worktree add ~/verify-tree HEAD && (cd ~/verify-tree && ./gradlew compileDebugJavaWithJavac -q && ./gradlew testDebugUnitTest 2>&1 | tail -5) ; git worktree remove --force ~/verify-tree`

## Changes applied (backups beside each file, gitignored as `*.bak*`)
1. `Pathfinder.hasLineOfSight` — added a `guard = dx+dy+2` loop bound + trailing `return false` (belt-and-braces; see corrections).
2. `Battle.playerAttack` — removed dead `&& enemy != null` check (applied by the unique-anchor script; `grep -n "dungeon != null && enemy != null"` should return nothing).
3. `Battle.enemyTurn` — clearing a defeated enemy now only overwrites `TILE_BOSS`, never stairs/special tiles.
4. `src/debug/.../DebugConfig.java` (`FORCE_LOOT=true`) and `src/release/.../DebugConfig.java` (`false`); `GameBalance` delegates `DEBUG_FORCE_LOOT`/`DEBUG_MODE` to `DebugConfig`.
5. `build.gradle` — `testOptions { unitTests { returnDefaultValues = true; ... testLogging } }` and `testImplementation 'junit:junit:4.13.2'`.
6. `src/test/java/com/knightlight/game/PlaythroughTest.java` — headless bot (reflective factories: adapt to real constructor signatures if `Game`/`Enemy` change).
7. `SaveGameManager.java` — `MacSigner` interface (package-private), `keystoreMac` kept as the production signer, `setMacSignerForTests(s)` test hook (`null` restores the keystore signer).
8. `src/test/java/com/knightlight/game/SaveGameManagerTest.java` — 14 tests; uses a temp `saves/` dir (`Files.createTempDirectory`) and a fixed HmacSHA256 key via the hook; never touches the real autosave or the keystore.
9. `.gitignore` — added `*.patchbak*`, `fix_*.py`, `fix-*.sh`.

## Corrections (don't re-litigate)
- `Pathfinder.hasLineOfSight` does terminate on its own; the "infinite loop" finding was retracted.
- `Enemy.findFleeStep` `Float.MIN_VALUE` bug was already fixed in source.
- Test-reader bug: `tc.find("failure") or tc.find("error")` swallows failures (Element truthiness) — use `is not None`.

## Audit disposition
- **Closed:** exported activities, `allowBackup`, debuggable, `DEBUG_FORCE_LOOT` release safety (now structural), debug-stats gating (user-verified), `enemyTurn` tile overwrite, save-path allowlist (`SaveGameManager.AllowlistedInputStream`), save/load round-trip and fail-closed behaviour (`SaveGameManagerTest`, 14 tests).
- **Open, ranked:** 1 Intent extras still carry `Serializable` Player/Enemy (local-only risk now; hygiene) — `getSerializable` at `BattleActivity:60-61`, `MainActivity:159`, `InventoryActivity:53`, `EquipmentActivity:110`. 2 `Equipment` public mutable fields encapsulation. 3 `CombatSystem` threading (main-thread discipline). 4 Release logging wrapper + narrowing 38 `catch (Exception)` (keep CrashHandler's and LootTable's). 5 Dead code: `EquipmentView`, unused `ReadWriteLock` in `InputValidator`, `Inventory` vs `InventorySystem`, duplicate rarity table `Palette` vs `EquipmentActivity`, `EQUIPMENT_SLOTS=10` vs 11 slots.
6 Merge artefacts in `Game` ~360-403, `GameView` 139-140/931-932, `Enemy:168`.

## Known weaknesses in SaveGameManager (from reading it)
- Signed path fails silently: `saveGame` returns false and only logs; `loadLatestGame` returns null for "no save" and "unreadable" alike, and MainActivity treats both the same. A persistent keystore failure would start a fresh game every launch with no user-visible signal. Track `saveGame`'s return at `MainActivity:618`.
- Non-`MAGIC` files all route to the legacy path, so a bit-flip in a signed header logs "legacy, no sidecar" rather than "corrupt header".
- Allowlist prefix `"java.util."` is wider than the object graph needs.

## Hard-won lessons
- `Game` constructs its own `Player` and ignores the one passed in (`samePlayer=false`) — everything must go through `game.getPlayer()`.
- `Battle.playerUsePotion()` is a no-op when out of potions/full — turn is not consumed; a bot loop must check state after and attack instead.
- Honest level 100 is unreachable by XP (threshold `100*1.5^(lvl-1)`); tests use `setLevel(100)`.
- In debug builds `DebugConfig.FORCE_LOOT=true` -> every kill drops loot; test numbers aren't representative of release drop rates.
- Save tests cannot reach the real HMAC path: the key lives in `AndroidKeyStore`, absent on the JVM. `SaveGameManager.setMacSignerForTests(MacSigner)` installs a fixed-key signer; pass `null` to restore the keystore signer (production default).
- A green local build does not mean a complete commit: a clean worktree is the cheap guard (once missed 7 untracked classes).
- `/tmp` is unwritable in Termux; worktrees/logs go under `$HOME`.
- JSON-ish heredoc patches: a `SKIP (already applied)` result is unreliable when the replacement text is generic — verify with grep.

## Suggested next session opener
`cd ~/roguelike && ./gradlew testDebugUnitTest 2>&1 | tail -5`
then pick up open item 1 — Intent extras: paste the `getSerializable` call sites and the matching `putExtra` side.
