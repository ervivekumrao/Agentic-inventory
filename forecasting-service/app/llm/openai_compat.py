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

logger = logging.getLogger("app.llm.openai_compat")


class OpenAiCompatProvider(LlmProvider):
    """
    OpenAI-compatible LLM provider adapter (supports OpenAI, Azure OpenAI, vLLM, Ollama).
    """

    def __init__(self, api_key: Optional[str] = None, model: Optional[str] = None, base_url: Optional[str] = None):
        self.api_key = api_key or os.getenv("OPENAI_API_KEY") or os.getenv("LLM_API_KEY")
        self.model = model or os.getenv("LLM_MODEL")
        self.base_url = (base_url or os.getenv("LLM_BASE_URL") or "https://api.openai.com/v1").rstrip("/")

        if not self.model:
            raise ValueError("LLM_MODEL environment variable must be specified for OpenAI provider.")

    async def complete(
        self,
        system: str,
        user: str,
        *,
        tools: Optional[List[Dict[str, Any]]] = None
    ) -> Optional[LlmResult]:
        if not self.api_key:
            logger.warning("OpenAI API key missing. Skipping completion.")
            return None

        url = f"{self.base_url}/chat/completions"
        headers = {
            "Authorization": f"Bearer {self.api_key}",
            "Content-Type": "application/json"
        }

        payload: Dict[str, Any] = {
            "model": self.model,
            "messages": [
                {"role": "system", "content": system},
                {"role": "user", "content": user}
            ],
            "response_format": {"type": "json_object"},
            "temperature": 0.4
        }

        if tools:
            payload["tools"] = tools

        try:
            async with httpx.AsyncClient(timeout=12.0) as client:
                res = await client.post(url, json=payload, headers=headers)
                if res.status_code == 200:
                    data = res.json()
                    content = data["choices"][0]["message"]["content"]
                    parsed = json.loads(content)
                    return LlmResult(
                        answer=parsed.get("answer", ""),
                        recommendations=parsed.get("recommendations", []),
                        risk_level=parsed.get("risk_level", "LOW")
                    )
                else:
                    logger.warning("OpenAI API error %d: %s", res.status_code, res.text)
        except Exception as e:
            logger.warning("OpenAI completion request failed: %s", e)
        return None
