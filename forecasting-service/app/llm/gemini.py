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

logger = logging.getLogger("app.llm.gemini")


class GeminiProvider(LlmProvider):
    """
    Google Gemini REST API adapter.
    """

    def __init__(self, api_key: Optional[str] = None, model: Optional[str] = None):
        self.api_key = api_key or os.getenv("GEMINI_API_KEY")
        self.model = model or os.getenv("LLM_MODEL")

        if not self.model:
            raise ValueError("LLM_MODEL environment variable must be specified for Gemini provider.")

    async def complete(
        self,
        system: str,
        user: str,
        *,
        tools: Optional[List[Dict[str, Any]]] = None
    ) -> Optional[LlmResult]:
        if not self.api_key:
            logger.warning("Gemini API key missing. Skipping completion.")
            return None

        base_url = os.getenv("GEMINI_BASE_URL", "https://generativelanguage.googleapis.com").rstrip("/")
        url = f"{base_url}/v1beta/models/{self.model}:generateContent"
        headers = {
            "x-goog-api-key": self.api_key,
            "Content-Type": "application/json"
        }

        payload = {
            "contents": [{
                "parts": [{"text": f"{system}\n\n{user}"}]
            }],
            "generationConfig": {
                "response_mime_type": "application/json",
                "temperature": 0.4
            }
        }

        try:
            async with httpx.AsyncClient(timeout=12.0) as client:
                res = await client.post(url, json=payload, headers=headers)
                if res.status_code == 200:
                    data = res.json()
                    content = data["candidates"][0]["content"]["parts"][0]["text"]
                    parsed = json.loads(content)
                    return LlmResult(
                        answer=parsed.get("answer", ""),
                        recommendations=parsed.get("recommendations", []),
                        risk_level=parsed.get("risk_level", "LOW")
                    )
                else:
                    logger.warning("Gemini API error %d: %s", res.status_code, res.text)
        except Exception as e:
            logger.warning("Gemini completion request failed: %s", e)
        return None
