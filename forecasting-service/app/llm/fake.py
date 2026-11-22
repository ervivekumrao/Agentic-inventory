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

from typing import Optional, Dict, Any, List
from app.llm.base import LlmProvider, LlmResult


class FakeLlmProvider(LlmProvider):
    """
    Deterministic Mock LLM Provider for unit and integration testing.
    """

    def __init__(self, answer: str = "Fake LLM Answer", risk_level: str = "LOW"):
        self.answer = answer
        self.risk_level = risk_level

    async def complete(
        self,
        system: str,
        user: str,
        *,
        tools: Optional[List[Dict[str, Any]]] = None
    ) -> Optional[LlmResult]:
        return LlmResult(
            answer=f"{self.answer}: Processed '{user[:30]}...'",
            recommendations=["Review test inventory items", "Maintain safety stock thresholds"],
            risk_level=self.risk_level
        )
