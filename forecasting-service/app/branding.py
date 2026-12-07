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

PRODUCT_NAME = os.getenv("APP_PRODUCT_NAME", "Agentic Inventory").strip()
if not PRODUCT_NAME:
    PRODUCT_NAME = "Agentic Inventory"

MCP_SERVER_NAME = os.getenv("MCP_SERVER_NAME", "AgenticInventory").strip()
if not MCP_SERVER_NAME:
    MCP_SERVER_NAME = "AgenticInventory"
