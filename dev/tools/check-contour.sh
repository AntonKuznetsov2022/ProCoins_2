#!/bin/sh
# Check contour by diff (AGENTS.md section 10): run exactly the checks the changed paths call for.
#   dev/tools/check-contour.sh [base] [--dry-run]    # base defaults to origin/main
# Mapping: dev/checks/**|*.md|strings.xml|dimens.xml -> checkRules (with every self-test); *.kt in app/src -> quick-check.sh --tests
# (Foo -> existing FooTest/Foo*Test); proguard-rules.pro|app/schemas|Room migrations (AppDatabase.kt,
# *Migration*.kt)|libs.versions.toml -> assembleRelease. Several contours -> the widest:
# checkRules < quick-check --tests < assembleRelease. Paths outside the table print as
# "outside contour". Uncommitted new files come from git ls-files --others. The plan prints
# canonical section 10 commands; the run uses gradlew and quick-check.sh on this OS.
set -eu

root=$(git rev-parse --show-toplevel 2>/dev/null) || { echo "check-contour: run inside the project git repository" >&2; exit 2; }
dry=0; base=
for arg in "$@"; do
    case $arg in
        --dry-run|-n) dry=1 ;;
        *) [ -z "$base" ] && base=$arg || { echo "check-contour: extra argument: $arg" >&2; exit 2; } ;;
    esac
done
base=${base:-origin/main}
git -C "$root" rev-parse --verify --quiet "$base^{commit}" >/dev/null || { echo "check-contour: no such ref: $base" >&2; exit 2; }
files=$( { git -C "$root" diff --name-only "$base"; git -C "$root" ls-files --others --exclude-standard; } | LC_ALL=C sort -u )
[ -n "$files" ] || { echo "check-contour: diff against $base is empty, nothing to run"; exit 0; }
test_kt=$(git -C "$root" ls-files -- app/src/test | grep '\.kt$' || true)

rules= quick= release= other=
while IFS= read -r f; do
    case $f in
        app/proguard-rules.pro|gradle/libs.versions.toml|app/schemas/*|*Migration*.kt|*/data/local/db/AppDatabase.kt)
            release="$release$f
" ;;
        app/src/*.kt) quick="$quick$f
" ;;
        dev/checks/*|*.md|*/strings.xml|*/dimens.xml) rules="$rules$f
" ;;
        *) other="$other$f
" ;;
    esac
done <<EOF
$files
EOF

# Test path under app/src/test/java -> fully qualified class name.
fqcn_of() { p=${1#app/src/test/java/}; printf '%s' "${p%.kt}" | tr '/' '.'; }
# For a changed Foo: existing FooTest / Foo*Test under app/src/test.
tests_for() {
    [ -n "$test_kt" ] || return 0
    printf '%s\n' "$test_kt" | while IFS= read -r t; do
        b=${t##*/}
        case $b in "$1"Test.kt|"$1"*Test.kt) fqcn_of "$t" ;; esac
    done
}

quick_plan=; tests_raw=
while IFS= read -r f; do
    [ -n "$f" ] || continue
    if [ "${f#app/src/test/java/}" != "$f" ]; then
        fq=$(fqcn_of "$f")
        quick_plan="$quick_plan$f (test: $fq)
"; tests_raw="$tests_raw$fq
"
    else
        name=${f##*/}
        found=$(tests_for "${name%.kt}" | LC_ALL=C sort -u)
        if [ -n "$found" ]; then
            quick_plan="$quick_plan$f (test: $(printf '%s' "$found" | tr '\n' ' ' | sed 's/ $//; s/ /, /g'))
"; tests_raw="$tests_raw$found
"
        else
            quick_plan="$quick_plan$f (no test)
"
        fi
    fi
done <<EOF
$quick
EOF
tests_list=$(printf '%s' "$tests_raw" | LC_ALL=C sort -u | grep . || true)

if [ -n "$release" ]; then choice="3 assembleRelease"
elif [ -n "$quick" ]; then choice="2 quick-check --tests"
elif [ -n "$rules" ]; then choice="1 checkRules"
else choice=; fi

join() { printf '%s' "$1" | awk 'NF { if (n++) printf ", "; printf "%s", $0 } END { printf "\n" }'; }
echo "check-contour: base=$base, files=$(printf '%s\n' "$files" | wc -l | tr -d ' ')"
rules_list=$(join "$rules"); [ -n "$rules_list" ] && echo "1 checkRules: $rules_list"
quick_list=$(join "$quick_plan"); [ -n "$quick_list" ] && echo "2 quick-check --tests: $quick_list"
release_list=$(join "$release"); [ -n "$release_list" ] && echo "3 assembleRelease: $release_list"
other_list=$(join "$other"); [ -n "$other_list" ] && echo "0 outside contour: $other_list"
if [ -z "$choice" ]; then
    echo "nothing to run: no contour from AGENTS.md section 10 matches the diff"
    exit 0
fi
echo "chosen contour: $choice"

cmd=; tests_args=
case $choice in
    1*) cmd="./gradlew checkRules" ;;
    2*) cmd="dev/tools/quick-check.sh"
        for t in $tests_list; do cmd="$cmd --tests $t"; tests_args="$tests_args --tests $t"; done ;;
    3*) cmd="./gradlew :app:assembleRelease" ;;
esac
echo "command: $cmd"
if [ "$dry" = 1 ]; then echo "(dry-run: nothing was executed)"; exit 0; fi

cd "$root"
case $choice in
    1*) exec sh "$root/gradlew" checkRules --console=plain ;;
    2*) exec sh "$root/dev/tools/quick-check.sh" $tests_args ;;
    3*) exec sh "$root/gradlew" :app:assembleRelease --console=plain ;;
esac
