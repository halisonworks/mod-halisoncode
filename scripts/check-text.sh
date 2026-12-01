#!/usr/bin/env bash
# Text checks that fail CI (issue #137). Run from anywhere in the repo: bash scripts/check-text.sh
set -u
cd "$(git rev-parse --show-toplevel)" || exit 2
fail=0

# 1. No em dash (U+2014) in any tracked text file. The pattern is built from its UTF-8 bytes,
# so this script does not contain the character. -I skips binary files.
# No tracked file had one on 2026-11-09, so nothing is excluded. If a vendored or generated file
# ever needs one, exclude its path here with a ':!path' pathspec and a comment saying why.
emdash=$(printf '\342\200\224')
if git grep -n -I -F -e "$emdash" -- .; then
    echo "check-text: em dash (U+2014) in the lines above. Rewrite the sentence." >&2
    fail=1
fi

# 2. No emoji or pictographs in any tracked text file: not in headings, lists, tables, docs, code or tests.
# Write words ("Yes", "Run") instead. A test that needs such a character spells it as a Java or JSON escape.
# The ranges are pictographs, symbols and dingbats, arrows, geometric shapes, and the emoji joiners and selectors.
emoji='[\x{1F000}-\x{1FAFF}\x{2600}-\x{27BF}\x{2B00}-\x{2BFF}\x{25A0}-\x{25FF}\x{2190}-\x{21FF}\x{FE0F}\x{200D}\x{20E3}]'
if git grep -n -I -P -e "$emoji" -- .; then
    echo "check-text: emoji or pictograph in the lines above. Use words instead." >&2
    fail=1
fi

# 3. No callout boxes or icon cards in pages and docs: Starlight asides (:::note and the like), GitHub alerts
# (> [!NOTE] and the like), Starlight <Card>, <Aside> and <Badge>, and staggered card grids. Write a plain heading and a
# paragraph instead. Icons on the site come from Lucide (site/src/components/Features.astro), in the text color.
boxes='^:::(note|tip|caution|danger)|^> \[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)\]|<(Card|Aside|Badge)[ >]|CardGrid stagger'
if git grep -n -I -E -e "$boxes" -- '*.md' '*.mdx' '*.astro'; then
    echo "check-text: callout box or icon card in the lines above. Use a heading and a paragraph." >&2
    fail=1
fi

# 4. These files must stay LF (issue #137). -U keeps the CR visible to grep on Windows (Git Bash).
for f in target/sim/api.ts target/libs/core/ns.ts target/libs/core/enums.d.ts; do
    if grep -U -q $'\r' "$f"; then
        echo "check-text: CRLF line endings in $f. Convert it to LF." >&2
        fail=1
    fi
done

[ "$fail" -eq 0 ] && echo "check-text: ok"
exit "$fail"
