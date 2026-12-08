#!/usr/bin/env bash
# Copyright (c) 2026 Vivek Umrao.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

# Installs Git pre-commit hook to automatically run local CI tests before commits.

set -e

HOOK_DIR=".git/hooks"
PRE_COMMIT_FILE="$HOOK_DIR/pre-commit"

if [ ! -d ".git" ]; then
    echo "❌ Error: Must be run from the root of the Git repository."
    exit 1
fi

mkdir -p "$HOOK_DIR"

cat << 'EOF' > "$PRE_COMMIT_FILE"
#!/usr/bin/env bash
# Git Pre-commit Hook - Agentic Inventory System

if [ "$SKIP_LOCAL_CI" = "1" ] || [ "$SKIP_TESTS" = "1" ]; then
    echo "⚠️ SKIP_LOCAL_CI flag detected. Skipping pre-commit local CI tests."
    exit 0
fi

echo "🔍 Running pre-commit CI verification tests..."
./scripts/ci_test_local.sh

if [ $? -ne 0 ]; then
    echo "❌ Local CI tests failed! Aborting commit."
    exit 1
fi
EOF

chmod +x "$PRE_COMMIT_FILE"
chmod +x scripts/ci_test_local.sh

COMMIT_MSG_FILE="$HOOK_DIR/commit-msg"
cat << 'EOF' > "$COMMIT_MSG_FILE"
#!/usr/bin/env bash
# Git Commit-Msg Hook - Enforces imperative title format with NO Conventional Commit prefixes.

MSG_FILE="$1"
FIRST_LINE=$(head -n 1 "$MSG_FILE")

if echo "$FIRST_LINE" | grep -iqE '^(feat|fix|chore|docs|refactor|test|tests|style|perf|build|ci|revert)(\([^)]+\))?!?:'; then
    echo "❌ Error: Conventional Commit prefixes (feat:, fix:, chore:, etc.) are NOT allowed."
    echo "   Use a plain, imperative title starting with a capital letter (e.g., 'Add owner filter to active reservations')."
    echo "   Rejected title: $FIRST_LINE"
    exit 1
fi
EOF

chmod +x "$COMMIT_MSG_FILE"

echo "✅ Git pre-commit & commit-msg hooks installed successfully!"
echo "👉 Local CI tests and commit-msg prefix validation will now run before every 'git commit'."
