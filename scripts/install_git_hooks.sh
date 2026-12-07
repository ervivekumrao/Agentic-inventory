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

echo "✅ Git pre-commit hook installed successfully in $PRE_COMMIT_FILE!"
echo "👉 Local CI tests will now automatically run before every 'git commit'."
