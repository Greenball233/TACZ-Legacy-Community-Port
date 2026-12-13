# Localization Guide

TACZ-Legacy pulls every player-facing string from plain text language files. Adding or finishing a language **does not require any code change** — it is one plain text file, submitted through a Pull Request.

- **Mod:** unofficial 1.12.2 Forge port of TaCZ
- **License:** GPL-3.0
- **Language files:** `src/main/resources/assets/tacz/lang/`
- **Baseline:** `en_us.lang` has **490 keys** (deduplicated) and is the source of truth.
- **Shipped locales:** **23** language files, all at full 490-key coverage.

---

## Supported languages

All 23 files reach full 490-key coverage (every baseline key has a translated value; placeholders and `§` color codes are aligned to the English file). They are split into two support states:

### Verified in-game

These are **fully supported and have been tested in the actual client with no known issues**. At present only English and Chinese fall in this group.

| Locale | Language | File | Keys | Status |
|---|---|---|---:|---|
| `en_us` | English (US) | `en_us.lang` | 490 | Verified in-game (baseline) |
| `zh_cn` | Chinese (Simplified) | `zh_cn.lang` | 490 | Verified in-game |
| `zh_tw` | Chinese (Traditional) | `zh_tw.lang` | 490 | Verified in-game |

### Translated only — pending native / player testing

The languages below have a complete translation, but **have not yet been verified by a native speaker or by players in-game**. Wording, terminology, and in some cases script shaping / layout may need revisions based on feedback. Treat them as usable but not yet confirmed.

| Locale | Language | File | Keys | Status |
|---|---|---|---:|---|
| `ar_sa` | Arabic | `ar_sa.lang` | 490 | Translated only, needs testing |
| `ca_es` | Catalan | `ca_es.lang` | 490 | Translated only, needs testing |
| `da_dk` | Danish | `da_dk.lang` | 490 | Translated only, needs testing |
| `de_de` | German | `de_de.lang` | 490 | Translated only, needs testing |
| `es_es` | Spanish | `es_es.lang` | 490 | Translated only, needs testing |
| `eu_es` | Basque | `eu_es.lang` | 490 | Translated only, needs testing |
| `fr_fr` | French | `fr_fr.lang` | 490 | Translated only, needs testing |
| `hi_in` | Hindi | `hi_in.lang` | 490 | Translated only, needs testing |
| `id_id` | Indonesian | `id_id.lang` | 490 | Translated only, needs testing |
| `it_it` | Italian | `it_it.lang` | 490 | Translated only, needs testing |
| `ja_jp` | Japanese | `ja_jp.lang` | 490 | Translated only, needs testing |
| `ko_kr` | Korean | `ko_kr.lang` | 490 | Translated only, needs testing |
| `nl_nl` | Dutch | `nl_nl.lang` | 490 | Translated only, needs testing |
| `pl_pl` | Polish | `pl_pl.lang` | 490 | Translated only, needs testing |
| `pt_br` | Portuguese (Brazil) | `pt_br.lang` | 490 | Translated only, needs testing |
| `ru_ru` | Russian | `ru_ru.lang` | 490 | Translated only, needs testing |
| `th_th` | Thai | `th_th.lang` | 490 | Translated only, needs testing |
| `tr_tr` | Turkish | `tr_tr.lang` | 490 | Translated only, needs testing |
| `uk_ua` | Ukrainian | `uk_ua.lang` | 490 | Translated only, needs testing |
| `vi_vn` | Vietnamese | `vi_vn.lang` | 490 | Translated only, needs testing |

> **How to read the status**
> - **Verified in-game** — confirmed working in a real client; no known display or wording problems.
> - **Translated only, needs testing** — the translation is complete, but it still awaits a native speaker and real players to review it inside the game. If you speak one of these languages and find a bad string, open an issue or a Pull Request.

### Notes on merged or limited locales

- **Malay (`ms_my`) is merged into `id_id`.** The two are mutually intelligible, so no standalone Malay file is shipped; Malay-speaking players select Indonesian.
- **Arabic / Hindi shaping:** Minecraft 1.12.2 has limited BIDI and Devanagari glyph-combining support. Even after a wording pass, right-to-left layout and conjunct rendering may not match a modern game client exactly.
- A few values are kept in English on purpose: brand names, weapon model names, achievement / meme titles, command names, and IDs (see rule 5 below).

---

## How it works

The game loads `lang/<locale>.lang` based on the player's selected game language. A line looks like this:

```
tooltip.tacz.chunk_loader.desc=Keeps surrounding chunks loaded so remote devices and farms keep running
```

- The part **before** `=` is the translation key — **never change it**.
- The part **after** `=` is the translated text — this is what you edit.

**Only `.lang` files are loaded by this version.** The `.json` files in the same folder are a parallel copy kept for the next-gen port and are **not read by 1.12.2** — do not edit them for this version.

### Key categories

The 490 baseline keys are grouped by their prefix. New content usually adds keys under one of these existing prefixes.

| Prefix | Count | Content |
|---|---:|---|
| `tooltip` | 102 | Gun / attachment / ammo / block / item hover descriptions and traits |
| `config` | 91 | Client and gameplay configuration options and descriptions |
| `gui` | 83 | Workbench / refit / ammo storage / chunk loader screen labels, buttons, hints |
| `advancement` | 56 | Advancement titles and descriptions |
| `message` | 37 | Chat messages, lock/unlock, lock-on, FPV drone, errors |
| `itemGroup` | 21 | Creative tab labels |
| `item` | 19 | Item names |
| `key` | 13 | Keybinding descriptions |
| `commands` | 12 | In-game command feedback |
| `tile` | 10 | Tile-entity block names |
| `entity` | 9 | Entity display names |
| `block` | 7 | Block names |
| `tacz` | 7 | Miscellaneous mod strings |
| `toast` | 4 | Toast notifications |
| `painting` | 4 | Painting / poster titles |
| `hud` | 2 | On-screen HUD text |
| `death` | 2 | Death messages |
| `jei` | 2 | JEI integration labels |
| `subtitle` | 2 | Sound subtitles |
| `custom` | 1 | Custom ad-hoc string |

---

## Translation rules

1. **Keep keys untouched.** Copy the key exactly, including dots and capitalization.
2. **Keep formatting codes.** Leave `§` color codes (e.g. `§a`, `§7`, `§c`) exactly where they are.
3. **Keep placeholders.** Leave `%s`, `%d` (and their order) unchanged; they are filled in by the game.
4. **Match the English file 1:1.** Do not add or remove lines. If a key has no translation yet, copy it from `en_us.lang` first, then translate the value.
5. **Do not translate proper names.** Mod names, item IDs, gun model names that are already brand names, achievement titles, and command names stay as-is.
6. **Encoding:** files are UTF-8 without BOM, one `key=value` per line, CRLF line endings, `#` starts a comment.

---

## Status and roadmap

- **Stage 1 — Back-fill missing keys (done):** restored full 484-key coverage across every shipped locale; verified placeholders, color codes, and coverage.
- **Stage 2 — Polish leftover copy (done, partially):** replaced values still identical to English, filled empty slots, and aligned terminology across the existing languages.
- **Stage 3 — New languages (done):** added Dutch, Arabic, and Hindi at full 484-key coverage.

**Open items**

- The "Translated only" languages await review by a native speaker and real players in-game; reported wording, terminology, or layout issues should be fixed through issues / Pull Requests.
- Verify on a real client that every locale appears in the in-game language dropdown; if a locale is not listed, fall back to merging it into an existing nearby language rather than shipping an unused file.
- Arabic and Hindi in particular may show limited BIDI / Devanagari shaping on 1.12.2.

---

## Contributing

### Finish an existing language

1. Fork the repository.
2. Open your language file in `src/main/resources/assets/tacz/lang/`.
3. Compare it against `en_us.lang` (the source of truth, 490 keys):
   - Fill in any missing keys.
   - Replace values that are still English with your translation.
   - Fix empty values.
4. Open a Pull Request. In the description, say which language you worked on.

### Add a new language

1. Fork the repository.
2. Copy `en_us.lang` to `<locale>.lang` using the Minecraft locale code (see the table above).
3. Translate every value after `=`.
4. Open a Pull Request.

### Locale codes

| Code | Language | Code | Language |
|---|---|---|---|
| `en_us` | English (US) | `ko_kr` | Korean |
| `zh_cn` | Chinese (Simplified) | `pl_pl` | Polish |
| `zh_tw` | Chinese (Traditional) | `pt_br` | Portuguese (Brazil) |
| `ca_es` | Catalan | `ru_ru` | Russian |
| `da_dk` | Danish | `th_th` | Thai |
| `de_de` | German | `tr_tr` | Turkish |
| `es_es` | Spanish | `uk_ua` | Ukrainian |
| `eu_es` | Basque | `vi_vn` | Vietnamese |
| `fr_fr` | French | `id_id` | Indonesian |
| `it_it` | Italian | `ja_jp` | Japanese |
| `ar_sa` | Arabic | `hi_in` | Hindi |
| `nl_nl` | Dutch | `—` | — |

Other standard Minecraft locale codes are welcome as well.

---

## Credit

Contributors are credited in the README and release notes. If you translate a language, include your GitHub username in the Pull Request description so it can be listed.

## Questions

Open an issue on the repository or leave a comment on CurseForge.
