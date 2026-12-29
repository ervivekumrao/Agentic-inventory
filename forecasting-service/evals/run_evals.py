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

import json
import os
import sys
from pathlib import Path

# Add forecasting-service root to python import path
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from app.agent import InventoryAIAgent


def run_benchmark():
    evals_dir = Path(__file__).resolve().parent
    dataset_file = evals_dir / "eval_dataset.json"

    if not dataset_file.exists():
        print(f"Dataset file {dataset_file} not found.", file=sys.stderr)
        sys.exit(1)

    with open(dataset_file, "r", encoding="utf-8") as f:
        cases = json.load(f)

    agent = InventoryAIAgent()
    total_cases = len(cases)
    passed_cases = 0

    print(f"=== Running Agentic Inventory AI Assistant Benchmark ({total_cases} test cases) ===")

    for case in cases:
        cid = case.get("id")
        query = case.get("query")
        expected_intent = case.get("expected_intent")

        intent, confidence = agent._classify_intent(query)
        intent_match = (str(intent) == expected_intent)

        if intent_match:
            passed_cases += 1
            status = f"PASS ({confidence:.2f})"
        else:
            status = f"FAIL (Got: {intent}, Expected: {expected_intent})"

        print(f"Case #{cid:02d}: '{query[:45]}...' -> {status}")

    pass_rate = (passed_cases / total_cases) * 100.0 if total_cases > 0 else 0.0
    print(f"\nBenchmark Execution Completed: {passed_cases}/{total_cases} Passed ({pass_rate:.1f}% Accuracy)")
    return pass_rate


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser(description="Run golden AI agent intent evaluation benchmark")
    parser.add_argument("--min-accuracy", type=float, default=67.5, help="Minimum required accuracy percentage")
    args = parser.parse_args()
    accuracy = run_benchmark()
    if accuracy < args.min_accuracy:
        print(f"ERROR: Accuracy {accuracy:.1f}% is below required threshold {args.min_accuracy:.1f}%", file=sys.stderr)
        sys.exit(1)
