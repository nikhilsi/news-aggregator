# Archive

Designs and measurements that the code or a live doc still points to. They say what was true on their date, not today.

| Doc | Why it is kept |
|-|-|
| [2026-11-414-today-design.md](2026-11-414-today-design.md) | The measurements behind Today's numbers |
| [2026-11-435-notifications-design.md](2026-11-435-notifications-design.md) | Why alerts work the way they do, and Apple's and Google's rules |
| [reviews/2026-11-01-inventory.md](reviews/2026-11-01-inventory.md) | Codes such as "O8" and "inventory 2.7" in code comments |
| [reviews/2026-11-01-spec-review.md](reviews/2026-11-01-spec-review.md) | Codes such as "R5" in code comments |
| [reviews/2026-11-01-reader-investigation.md](reviews/2026-11-01-reader-investigation.md) | What `measure-reader.mjs` measures, and the first results |
| [reviews/2026-11-01-sources-research.md](reviews/2026-11-01-sources-research.md) | How the sources were picked |
| [reviews/2026-11-05-source-replacements.md](reviews/2026-11-05-source-replacements.md), [reviews/2026-12-30-source-replacements.md](reviews/2026-12-30-source-replacements.md) | Tested feeds, spares included |

**Older ones are in git's history.** The commit `63dd0a1` still has them all: the first design (`PROJECT.md`), the plans for the first iPhone and Android apps, the Cloudflare move, the full Android 2.2 spec, the App Store guide for a first submission, and the other reviews. For example:

```bash
git show 63dd0a1:docs/archive/2026-02-app-store-first-submission.md
git ls-tree -r --name-only 63dd0a1 docs/archive
```
