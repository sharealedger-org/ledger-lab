#!/usr/bin/env bash
# Launch corpus-run dashboards. macOS only (Bash job control, no engine work).
#
# GUI session (loginwindow present):
#   - corpus_dashboard_html.sh --watch runs in the background, re-writing
#     corpus_dashboard.html every 20s.
#   - corpus_dashboard.html is opened in VS Code / default browser via `open`.
#   - No Terminal window is opened.
#
# Headless / SSH session (no loginwindow):
#   - dashboard_full_corpus.sh runs directly in the current terminal (foreground).
#   - corpus_dashboard.html can be written once with:
#       bash scripts/corpus_dashboard_html.sh
#
# Usage: bash scripts/open_run_windows.sh [refresh-seconds]
# VA_LOGS and VA_OUT select run directories (defaults match the launcher). VA_RUN_ROOT selects an unattended run (run_unattended.sh).
set -u
[[ "$(uname -s)" == "Darwin" ]] || { echo "macOS only." >&2; exit 1; }

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$SCRIPT_DIR/.." && pwd)"
LOGS="${VA_LOGS:-$HOME/workspace/va_fresh_logs}"
OUT="${VA_OUT:-$HOME/workspace/va_fresh_root/output_full}"
# VA_RUN_ROOT (set by scripts/run_unattended.sh) selects an unattended run; its watch log lives in the run's logs/.
[[ -z "${VA_RUN_ROOT:-}" ]] || LOGS="$VA_RUN_ROOT/logs"
N="${1:-30}"
[[ "$N" =~ ^[1-9][0-9]*$ ]] || { echo "Refresh interval must be a positive integer" >&2; exit 1; }

# ── headless detection ────────────────────────────────────────────────────────
# loginwindow runs only during an active macOS GUI desktop session.
# Absent in pure SSH / headless environments.
if ! pgrep -x loginwindow >/dev/null 2>&1; then
  echo "Headless session detected — running terminal dashboard in this terminal." >&2
  echo "corpus_dashboard.html can be written once with: bash scripts/corpus_dashboard_html.sh" >&2
  exec env VA_LOGS="$LOGS" VA_OUT="$OUT" bash "$REPO/scripts/dashboard_full_corpus.sh" "$N"
fi

# ── GUI session ───────────────────────────────────────────────────────────────
# Kill any prior --watch instance so only one runs at a time.
pkill -f "corpus_dashboard_html.sh --watch" 2>/dev/null || true
sleep 0.5

# Start --watch in the background, fully detached from this process group.
# Redirect stdout+stderr to a log file; setsid is unavailable on macOS so
# we use a login shell invocation which creates its own session.
bash -l -c "cd $(printf '%q' "$REPO") && bash scripts/corpus_dashboard_html.sh --watch \
  >> $(printf '%q' "$LOGS")/corpus_dashboard_html_watch.log 2>&1" &
disown $!

# Write one snapshot immediately so the file exists before `open` fires.
bash "$REPO/scripts/corpus_dashboard_html.sh" > /dev/null 2>&1 || true

# Open the HTML file in VS Code / default browser.
open "$REPO/corpus_dashboard.html"
echo "corpus_dashboard.html opened — HTML --watch running in background (log: $LOGS/corpus_dashboard_html_watch.log)" >&2
