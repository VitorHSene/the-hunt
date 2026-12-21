# Refactor plan

A readability and structure pass on the-hunt against the house Hytale conventions. Gameplay, AI,
tuning values, commands and asset ids stay exactly as they are. Each step is one commit and must
build with all tests passing.

## Starting point

- The code has no inline comments and no javadoc, so a reader gets no map of the design.
- `SurvivalMode` is 1190 lines and does the lobby, the intro, the match, the map props and input.
- `Werewolf` mixes the wolf's lifecycle with its clue feed and a set of log-description helpers.
- Fields are declared between methods in several classes (`SurvivalMode`, `Werewolf`).
- Log lines carry a `[NpcAiLab]` tag the plugin logger already prints, and `SurvivalEvents` logs
  through `java.util.logging` instead of the plugin logger.
- Packages `commands/` and `systems/` are plural where the house layout uses `command/` and `system/`.
- `build.gradle.kts` hardcodes the pre-release server jar. That channel is now 0.9.0-pre.2 built
  for Java 27, so the project no longer compiles with its Java 25 toolchain.
- The README lacks the house sections (Install, Commands, Settings, Notes).

## Steps

1. `build`: the server jar becomes a `hytale.server.jar` Gradle property. The default points at the
   launcher's release channel (0.8.3, Java 25), the newest build this code compiles against.
2. `refactor`: plain log sentences. Drop the `[NpcAiLab]` tags; `SurvivalEvents` logs through
   `HytaleLogger` with `withCause`.
3. `refactor`: package names by role: `commands` -> `command`, `systems` -> `system`.
   `corecomponents` stays: it is the engine's own name for registered sensors and actions.
4. `refactor(survival)`: fields and nested types at the top of `SurvivalMode` and `Werewolf`;
   `PlayerState` moves to its own file.
5. `refactor(survival)`: HUD fades move onto `SurvivalHud.fadeTo`, and the intro (actor wolf, cues,
   fallback timer, token) moves out of `SurvivalMode` into `MatchIntro`.
6. `refactor(survival)`: the map props (keys, throwables, thrown rocks, bats, the old door seal)
   move out of `SurvivalMode` into `MatchProps`.
7. `refactor(werewolf)`: the log-description helpers (`facing`, `target`, `footsteps`,
   `crouching`, `routeProgress`) move out of `Werewolf` into `WolfReport`.
8. `docs`: class javadoc on the core classes: what each is and the non-obvious why.
9. `docs`: README in the house section order, keeping the feature list and clips.

## Out of scope (behaviour or wider churn)

- Nullability annotations across the codebase: too much churn for one pass, add per file when
  touched.
- `/ai` only replies "NPC AI lab is running." Removing it changes the command set.
- `Werewolf.despawnPrey` sweeps a fixed test area (1080 60 330, radius 200). Moving it to config
  adds a setting; left as is.
- `SensorHuntScore.LAST_LOG` is keyed by `Ref`. It prunes invalid refs, so it does not leak, but
  the house rule prefers uuid keys.
- `manifest.json` keeps `"ServerVersion": "*"`; pinning a range could stop the mod loading.
- Porting to 0.9.0-pre / Java 27.

## Verification

- `./gradlew build` after every step: compiles against 0.8.3 and the 67 unit tests pass.
- Boot the local test server on the 0.8.3 release jar with the built mod and grep the log for
  `survival: validation: N checks, 0 missing - all good` and the wolf's `ready` line.
- Gameplay (intro, props, wolf) needs an in-game run by Vitor; see the test list in the hand-over.
