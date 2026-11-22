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

import os
import logging
from typing import Optional
from app.llm.base import LlmProvider
from app.llm.openai_compat import OpenAiCompatProvider
from app.llm.gemini import GeminiProvider
from app.llm.anthropic import AnthropicProvider
from app.llm.fake import FakeLlmProvider

logger = logging.getLogger("app.llm.registry")

ALLOWED_PROVIDERS = {"none", "openai_compat", "gemini", "anthropic", "fake"}


def get_llm_provider(provider_name: str, model_name: Optional[str] = None) -> Optional[LlmProvider]:
    """
    Factory resolving LLM provider instance from name and optional model override.
    Fails fast if provider_name is not 'none' and model_name is missing.
    """
    p_name = (provider_name or "none").strip().lower()

    if p_name not in ALLOWED_PROVIDERS:
        raise ValueError(f"Unknown LLM provider '{provider_name}'. Allowed providers: {sorted(list(ALLOWED_PROVIDERS))}")

    if p_name == "none":
        return None

    model = model_name or os.getenv("LLM_MODEL")
    if not model and p_name != "fake":
        raise ValueError(f"LLM_MODEL environment variable must be specified when LLM_PROVIDER '{p_name}' is enabled.")

    if p_name == "openai_compat":
        return OpenAiCompatProvider(model=model)
    elif p_name == "gemini":
        return GeminiProvider(model=model)
    elif p_name == "anthropic":
        return AnthropicProvider(model=model)
    elif p_name == "fake":
        return FakeLlmProvider()

    return None


def resolve_provider_from_env() -> Optional[LlmProvider]:
    """
    Resolves active provider based on LLM_PROVIDER environment variable.
    """
    p_name = os.getenv("LLM_PROVIDER", "none")
    return get_llm_provider(p_name)
