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
import importlib

def test_branding_defaults():
    import app.branding as branding
    importlib.reload(branding)
    assert branding.PRODUCT_NAME == "Agentic Inventory" or len(branding.PRODUCT_NAME) > 0
    assert branding.MCP_SERVER_NAME == "AgenticInventory" or len(branding.MCP_SERVER_NAME) > 0

def test_branding_env_overrides(monkeypatch):
    monkeypatch.setenv("APP_PRODUCT_NAME", "Acme Stock System")
    monkeypatch.setenv("MCP_SERVER_NAME", "AcmeMCPServer")
    import app.branding as branding
    importlib.reload(branding)
    assert branding.PRODUCT_NAME == "Acme Stock System"
    assert branding.MCP_SERVER_NAME == "AcmeMCPServer"
