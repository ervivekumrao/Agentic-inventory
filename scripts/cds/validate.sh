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

set -euo pipefail

ARCHIVE_PATH=${1:-"/app/cds/app.jsa"}

if [ ! -f "${ARCHIVE_PATH}" ]; then
  echo "❌ AppCDS archive file not found at ${ARCHIVE_PATH}."
  exit 1
fi

SIZE=$(wc -c < "${ARCHIVE_PATH}" | tr -d ' ')
MIN_SIZE=1048576 # 1 MB minimum valid CDS size

if [ "${SIZE}" -lt "${MIN_SIZE}" ]; then
  echo "❌ AppCDS archive at ${ARCHIVE_PATH} is too small or corrupt (${SIZE} bytes < ${MIN_SIZE} bytes)."
  exit 1
fi

echo "✅ AppCDS archive validated: ${ARCHIVE_PATH} (${SIZE} bytes)."
