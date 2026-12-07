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
import logging
import os
import httpx
from typing import Optional, Dict, Any, List
from app.llm.base import LlmProvider, LlmResult

logger = logging.getLogger("app.llm.anthropic")


class AnthropicProvider(LlmProvider):
    """
    Anthropic Messages REST API adapter.
    """

    def __init__(self, api_key: Optional[str] = None, model: Optional[str] = None):
        self.api_key = api_key or os.getenv("ANTHROPIC_API_KEY")
        self.model = model or os.getenv("LLM_MODEL")

        if not self.model:
            raise ValueError("LLM_MODEL environment variable must be specified for Anthropic provider.")

    async def complete(
        self,
        system: str,
        user: str,
        *,
        tools: Optional[List[Dict[str, Any]]] = None
    ) -> Optional[LlmResult]:
        if not self.api_key:
            logger.warning("Anthropic API key missing. Skipping completion.")
            return None

        base_url = os.getenv("ANTHROPIC_BASE_URL", "https://api.anthropic.com").rstrip("/")
        url = f"{base_url}/v1/messages"
        headers = {
            "x-api-key": self.api_key,
            "anthropic-version": "2023-06-01",
            "Content-Type": "application/json"
        }

        payload = {
            "model": self.model,
            "max_tokens": 1024,
            "system": system,
            "messages": [
                {"role": "user", "content": user}
            ]
        }

        try:
            async with httpx.AsyncClient(timeout=12.0) as client:
                res = await client.post(url, json=payload, headers=headers)
                if res.status_code == 200:
                    data = res.json()
                    content = data["content"][0]["text"]
                    parsed = json.loads(content)
                    return LlmResult(
                        answer=parsed.get("answer", ""),
                        recommendations=parsed.get("recommendations", []),
                        risk_level=parsed.get("risk_level", "LOW")
                    )
                else:
                    logger.warning("Anthropic API error %d: %s", res.status_code, res.text)
        except Exception as e:
            logger.warning("Anthropic completion request failed: %s", e)
        return None
