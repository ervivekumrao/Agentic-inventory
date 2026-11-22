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

from dataclasses import dataclass
from typing import Protocol, Optional, Dict, Any, List


@dataclass
class LlmResult:
    answer: str
    recommendations: List[str]
    risk_level: str
    tool_calls: Optional[List[Dict[str, Any]]] = None


class LlmProvider(Protocol):
    async def complete(
        self,
        system: str,
        user: str,
        *,
        tools: Optional[List[Dict[str, Any]]] = None
    ) -> Optional[LlmResult]:
        """
        Executes a completion request against the configured LLM provider.
        """
        ...
