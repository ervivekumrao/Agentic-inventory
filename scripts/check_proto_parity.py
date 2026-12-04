#!/usr/bin/env python3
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

"""Verifies that root proto/ and forecasting-service/proto/ stay byte-for-byte identical (R3-D1c / D8)."""

import pathlib
import sys


def main() -> int:
    repo_root = pathlib.Path(__file__).resolve().parent.parent
    root_proto = repo_root / "proto"
    py_proto = repo_root / "forecasting-service" / "proto"

    root_files = {p.relative_to(root_proto): p.read_bytes() for p in sorted(root_proto.rglob("*.proto"))}
    py_files = {p.relative_to(py_proto): p.read_bytes() for p in sorted(py_proto.rglob("*.proto"))}

    if not root_files:
        print("ERROR: No .proto files found under proto/", file=sys.stderr)
        return 1

    if root_files != py_files:
        print("ERROR: Proto drift detected between proto/ and forecasting-service/proto/", file=sys.stderr)
        missing_in_py = set(root_files) - set(py_files)
        extra_in_py = set(py_files) - set(root_files)
        differing = [k for k in set(root_files) & set(py_files) if root_files[k] != py_files[k]]
        if missing_in_py:
            print(f"  Missing in forecasting-service/proto: {sorted(map(str, missing_in_py))}", file=sys.stderr)
        if extra_in_py:
            print(f"  Extra in forecasting-service/proto: {sorted(map(str, extra_in_py))}", file=sys.stderr)
        if differing:
            print(f"  Differing contents: {sorted(map(str, differing))}", file=sys.stderr)
        return 1

    print(f"Proto parity verified: {len(root_files)} file(s) identical between proto/ and forecasting-service/proto/.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
